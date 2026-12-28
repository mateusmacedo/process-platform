# Prova da troca de versão do painel no Floci (#257, 28/12/2026)

Roteiro usado antes de desenhar a troca, com os resultados no [relatório de decisões](../GH-254-relatorio-de-decisoes.md). Ele cria um serviço temporário (`poc-panel`) e uma regra que só vale para `poc.localhost`, e remove os dois no fim (`down`).

As duas imagens saem do `Dockerfile` do painel, com código diferente, e cada uma ganha a pasta `/assets`, do UID 65532, declarada como volume.

## Roteiro

```bash
#!/usr/bin/env bash
# Prova da #257 no Floci, isolada: serviço `poc-panel` e uma regra que só vale para o endereço poc.localhost.
# uso: poc.sh up <imagem> | version <n> | down | state
set -euo pipefail
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_DEFAULT_REGION=us-east-1 AWS_ENDPOINT_URL=http://localhost:4566
CLUSTER=process-platform-local
NAME=poc-panel
param() { aws ssm get-parameter --name "/process-platform/local/us-east-1/platform/$1" --query Parameter.Value --output text; }
tg_arn() { aws elbv2 describe-target-groups --names "$NAME" --query 'TargetGroups[0].TargetGroupArn' --output text; }

register_version() {
  local image="$1" version="$2"
  aws ecs register-task-definition --family "$NAME" --requires-compatibilities FARGATE --network-mode awsvpc \
    --cpu 256 --memory 512 --container-definitions "$(jq -n --arg image "$image" --arg version "$version" --arg name "$NAME" '[{
      name: $name, image: $image, essential: true, stopTimeout: 30,
      portMappings: [{containerPort: 8080, protocol: "tcp"}],
      environment: [{name: "PORT", value: "8080"}, {name: "APP_VERSION", value: $version}, {name: "APP_STAGE", value: "local"}]
    }]')" --query taskDefinition.taskDefinitionArn --output text
}

# A tarefa leva os estáticos da versão anterior: dois containers copiam os deles para o volume antes de o painel subir.
register_with_previous() {
  local image="$1" version="$2" previous="$3"
  local static=/app/apps/frontend/backoffice/.next/static
  local copy="require('node:fs').cpSync('${static}', '/assets', {recursive: true}); console.log('copiado')"
  aws ecs register-task-definition --family "$NAME" --requires-compatibilities FARGATE --network-mode awsvpc \
    --cpu 256 --memory 512 --volumes '[{"name":"assets"}]' \
    --container-definitions "$(jq -n --arg image "$image" --arg version "$version" --arg name "$NAME" --arg previous "$previous" --arg static "$static" --arg copy "$copy" '
      def copier(n; i): {name: n, image: i, essential: false, entryPoint: ["/nodejs/bin/node", "-e", $copy], command: [], mountPoints: [{sourceVolume: "assets", containerPath: "/assets"}]};
      [copier("previous-assets"; $previous), (copier("own-assets"; $image) + {dependsOn: [{containerName: "previous-assets", condition: "SUCCESS"}]}),
       {name: $name, image: $image, essential: true, stopTimeout: 30,
        dependsOn: [{containerName: "previous-assets", condition: "SUCCESS"}, {containerName: "own-assets", condition: "SUCCESS"}],
        mountPoints: [{sourceVolume: "assets", containerPath: $static, readOnly: true}],
        portMappings: [{containerPort: 8080, protocol: "tcp"}],
        environment: [{name: "PORT", value: "8080"}, {name: "APP_VERSION", value: $version}, {name: "APP_STAGE", value: "local"}]}]')" \
    --query taskDefinition.taskDefinitionArn --output text
}

case "$1" in
  keep)
    td="$(register_with_previous "$2" "$3" "$4")"
    aws ecs update-service --cluster "$CLUSTER" --service "$NAME" --task-definition "$td" --query 'service.deployments[].[status,taskDefinition]' --output text
    ;;
  up)
    td="$(register_version "$2" poc-v1)"
    tg="$(aws elbv2 create-target-group --name "$NAME" --protocol HTTP --port 8080 --target-type ip --vpc-id "$(param vpc/id)" \
      --health-check-path /favicon.ico --matcher HttpCode=200 --health-check-interval-seconds 5 --health-check-timeout-seconds 2 \
      --healthy-threshold-count 2 --unhealthy-threshold-count 2 --query 'TargetGroups[0].TargetGroupArn' --output text)"
    aws elbv2 modify-target-group-attributes --target-group-arn "$tg" --attributes \
      Key=stickiness.enabled,Value=true Key=stickiness.type,Value=lb_cookie Key=deregistration_delay.timeout_seconds,Value=20 >/dev/null
    aws elbv2 create-rule --listener-arn "$(param alb/panel-listener-arn)" --priority 10 \
      --conditions Field=host-header,Values=poc.localhost --actions "Type=forward,TargetGroupArn=$tg" \
      --query 'Rules[0].RuleArn' --output text
    aws ecs create-service --cluster "$CLUSTER" --service-name "$NAME" --task-definition "$td" --desired-count 2 --launch-type FARGATE \
      --network-configuration "awsvpcConfiguration={subnets=[$(param public-subnets/ids)],securityGroups=[$(param services-security-group/id)],assignPublicIp=ENABLED}" \
      --deployment-configuration minimumHealthyPercent=100,maximumPercent=200 --health-check-grace-period-seconds 30 \
      --load-balancers "targetGroupArn=$tg,containerName=$NAME,containerPort=8080" --query service.status --output text
    ;;
  version)
    td="$(register_version "$2" "$3")"
    aws ecs update-service --cluster "$CLUSTER" --service "$NAME" --task-definition "$td" --query 'service.deployments[].[status,taskDefinition]' --output text
    ;;
  state)
    aws ecs describe-services --cluster "$CLUSTER" --services "$NAME" --query 'services[0].deployments[].[status,runningCount,rolloutState,taskDefinition]' --output text
    aws elbv2 describe-target-health --target-group-arn "$(tg_arn)" --query 'TargetHealthDescriptions[].[Target.Id,TargetHealth.State]' --output text
    ;;
  down)
    aws ecs update-service --cluster "$CLUSTER" --service "$NAME" --desired-count 0 >/dev/null || true
    aws ecs delete-service --cluster "$CLUSTER" --service "$NAME" --force --query service.status --output text || true
    tg="$(tg_arn)"
    for rule in $(aws elbv2 describe-rules --listener-arn "$(param alb/panel-listener-arn)" --query "Rules[?Priority=='10'].RuleArn" --output text); do
      aws elbv2 delete-rule --rule-arn "$rule"
    done
    aws elbv2 delete-target-group --target-group-arn "$tg"
    for td in $(aws ecs list-task-definitions --family-prefix "$NAME" --query 'taskDefinitionArns[]' --output text); do
      aws ecs deregister-task-definition --task-definition "$td" --query taskDefinition.status --output text
    done
    ;;
esac
```

## Cliente que navega durante a troca

```js
// Cliente que navega sem parar durante a troca de versão. uso: node probe.mjs <segundos>
import https from 'node:https';

const seconds = Number(process.argv[2]);
const start = Date.now();
const elapsed = () => Math.round((Date.now() - start) / 1000);
const agent = new https.Agent({ keepAlive: true, rejectUnauthorized: false });
const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function get(path, jar) {
  return new Promise((resolve) => {
    const headers = { host: 'poc.localhost:3000' };
    if (jar.size > 0) {
      headers.cookie = [...jar].map(([k, v]) => `${k}=${v}`).join('; ');
    }
    const request = https.get(
      {
        host: '127.0.0.1',
        port: 3000,
        servername: 'poc.localhost',
        path,
        headers,
        agent,
        timeout: 15_000,
      },
      (response) => {
        for (const line of response.headers['set-cookie'] ?? []) {
          const [pair] = line.split(';');
          const at = pair.indexOf('=');
          jar.set(pair.slice(0, at), pair.slice(at + 1));
        }
        const chunks = [];
        response.on('data', (chunk) => chunks.push(chunk));
        response.on('error', (error) =>
          resolve({ status: error.code, body: '' }),
        );
        response.on('end', () =>
          resolve({
            status: response.statusCode,
            body: Buffer.concat(chunks).toString(),
          }),
        );
      },
    );
    request.on('timeout', () => request.destroy(new Error('timeout')));
    request.on('error', (error) =>
      resolve({ status: error.code ?? error.message, body: '' }),
    );
  });
}

const totals = {};
const failures = [];
const versions = {};
function count(group, kind, status, detail) {
  const key = `${group} ${kind} ${status}`;
  totals[key] = (totals[key] ?? 0) + 1;
  if (status !== 200) {
    failures.push(`${elapsed()}s ${group} ${kind} ${status} ${detail}`);
  }
}

async function navigate(group, sticky) {
  const jar = new Map();
  while (elapsed() < seconds) {
    if (!sticky) {
      jar.clear();
    }
    const page = await get('/entrar', jar);
    const version = page.body.match(/poc-v\d+/)?.[0] ?? 'nenhuma';
    count(group, 'pagina', page.status, version);
    const bucket = `${Math.floor(elapsed() / 10) * 10}s`;
    versions[bucket] ??= {};
    versions[bucket][version] = (versions[bucket][version] ?? 0) + 1;
    await pause(400);
    const files = [
      ...new Set(
        page.body.match(/\/_next\/static\/[^"\\]+\.js\?dpl=[^"\\]+/g) ?? [],
      ),
    ];
    if (!sticky) {
      jar.clear();
    }
    const answers = await Promise.all(files.map((file) => get(file, jar)));
    answers.forEach(({ status }, i) =>
      count(
        group,
        'arquivo',
        status,
        `da pagina ${version} ${files[i].slice(14, 50)}`,
      ),
    );
    await pause(400);
  }
}

await Promise.all([
  ...Array.from({ length: 4 }, () => navigate('com-afinidade', true)),
  ...Array.from({ length: 4 }, () => navigate('sem-afinidade', false)),
]);
console.log(JSON.stringify({ totals, versions }, null, 1));
console.log(`falhas: ${failures.length}`);
console.log(failures.slice(0, 40).join('\n'));
process.exit(0);
```
