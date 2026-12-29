# nx-serverless

[![Quality gate](https://sonarcloud.io/api/project_badges/measure?project=mateusmacedo_process-platform&metric=alert_status)](https://sonarcloud.io/summary/overall?id=mateusmacedo_process-platform) [Métricas desta pasta no SonarQube Cloud](https://sonarcloud.io/code?id=mateusmacedo_process-platform&selected=mateusmacedo_process-platform%3Atools%2Fserverless)

Plugin Nx local que infere targets para serviços do Serverless Framework v4 a
partir de cada `serverless.yml` do workspace, com executors de validação e de
build Go, generators de serviços Go e Java (Quarkus) e o generator de lib Java
compartilhada.

## Registro

O `tools/` fica fora do workspace pnpm, então o plugin entra no `nx.json` pelo
caminho relativo:

```json
{
  "plugin": "./tools/serverless",
  "options": {
    "defaultConfiguration": "floci",
    "defaultGoArchitecture": "arm64"
  }
}
```

Sem `serverlessCommand`, os targets chamam o `serverless` instalado na raiz
direto com `node` (`node ../../../node_modules/serverless/run.js`), sem passar
pelo `pnpm exec`, que roda o check de dependências do pnpm a cada comando. Sem
o pacote instalado, o comando cai para o `serverless` do PATH.

Os executors e generators são referenciados do mesmo jeito:
`./tools/serverless:validate`, `./tools/serverless:go-build`,
`./tools/serverless:service-go`, `./tools/serverless:service-java` e
`./tools/serverless:lib-java`.

## Opções

| Opção                   | Padrão                  | Uso                                                                |
| ----------------------- | ----------------------- | ------------------------------------------------------------------ |
| `defaultConfiguration`  | `floci`                 | Configuration usada quando o comando não traz `-c`.                |
| `defaultGoArchitecture` | `arm64`                 | Arquitetura Go quando o manifesto não define uma.                  |
| `serverlessCommand`     | bin instalado           | Sobrescreve o CLI; sem ela, `node node_modules/serverless/run.js`. |
| `gradleCommand`         | `./gradlew`             | Comando do Gradle para os serviços Java, rodado da raiz.           |
| `flociEndpoint`         | `http://localhost:4566` | `AWS_ENDPOINT_URL` da configuration `floci`.                       |
| `flociRegion`           | `us-east-1`             | Região da configuration `floci`.                                   |
| `*TargetName`           | ver abaixo              | Renomeia `pre-deploy`, `package`, `deploy`, `remove` etc.          |

## Targets inferidos

| Target       | Linguagem | Cache | Depende de            | Configurations            |
| ------------ | --------- | ----- | --------------------- | ------------------------- |
| `pre-deploy` | todas     | sim   | `build`               | floci, dev, homolog, prod |
| `package`    | todas     | não   | `pre-deploy`, `build` | floci, dev, homolog, prod |
| `deploy`     | todas     | não   | `pre-deploy`, `build` | floci, dev, homolog, prod |
| `pre-remove` | todas     | não   |                       | floci, dev, homolog       |
| `remove`     | todas     | não   | `pre-remove`          | floci, dev, homolog       |
| `build`      | todas     | sim   |                       | floci, dev, homolog, prod |
| `test`       | Go        | sim   |                       |                           |
| `lint`       | Go        | sim   |                       |                           |

Em Go, o `lint` roda na raiz do projeto: falha listando os arquivos que o
`tools/go-fmt-check.sh` aponta (o `gofmt -l` dos `.go` versionados e novos,
mesmo script do `ci.yml` e do `release.yml`) e, se não houver nenhum, roda o
`go vet ./...`. Os inputs são os `.go`, o `go.mod`, o `go.sum`, a versão do Go
e o próprio script.

A linguagem vem de `custom.nxServerless.language` (`go` ou `java`); sem ela,
de `go.mod` ou de um `build.gradle(.kts)` com o plugin `io.quarkus` na raiz do
projeto. Serviço em TypeScript não é inferido nem validado: TypeScript fica só
no painel ([ADR 0027](../../docs/adr/0027-linguagens-do-backend-de-processos.md)).

### Java (Quarkus com Gradle)

O `build` delega ao Gradle a partir da raiz do workspace:
`./gradlew <projeto>:quarkusBuild --console=plain`, que gera o zip sem passar
pelo `check`. O `test` e os demais targets do Gradle vêm do `@nx/gradle`, que
infere a mesma raiz; o plugin não os declara para não sobrescrevê-los. Os
inputs do build incluem `^production`, para que mudanças em projetos Gradle
aninhados (como um `core`) invalidem o cache. O projeto Gradle vem de
`custom.nxServerless.gradleProject` ou, sem a chave, do caminho do projeto
(`apps/backend/x` vira `:apps:backend:x`).

- Configuration `floci` (a padrão): build JVM, rápido para o ciclo local.
- `dev`, `homolog` e `prod`: build nativo, com
  `-Dquarkus.native.enabled=true -Dquarkus.native.container-build=true
  -Dquarkus.package.jar.enabled=false` (o Quarkus no Gradle não gera nativo e
  JAR juntos).

O artefato é o `package.artifact` do manifesto. Como o runtime muda entre JVM
(`java21`) e nativo (`provided.al2023`), o manifesto pode usar
`runtime: ${param:runtime}` com `params` por stage; o `validate` resolve essa
forma pelo stage, com fallback em `params.default`.

### Configurations

| Configuration | Stage     | Ambiente                                                             |
| ------------- | --------- | -------------------------------------------------------------------- |
| `floci`       | `local`   | `AWS_ENDPOINT_URL` do Floci, credenciais `test` e `SLS_ARCH` do host |
| `dev`         | `dev`     | Credenciais AWS do ambiente                                          |
| `homolog`     | `homolog` | Credenciais AWS do ambiente                                          |
| `prod`        | `prod`    | Credenciais AWS do ambiente                                          |

Sem configuration, os comandos do Serverless falham de propósito. Isso só
acontece quando a `defaultConfiguration` escolhida não existe no target (por
exemplo, `prod` no `remove`).

O Nx só repassa às dependências a configuration pedida na linha de comando.
Por isso o `build` Go também tem `defaultConfiguration`: `nx run svc:deploy`
compila para o host (Floci) e `nx run svc:deploy -c prod` compila para a
arquitetura do manifesto.

## Executors

### validate

Recusa o deploy quando:

- falta `custom.nxServerless` ou a linguagem declarada difere da inferida;
- `provider.name` não é `aws`, o `service` não é kebab-case ou há `extends`;
- o stage não está em `local`, `dev`, `homolog` ou `prod`;
- o runtime não é `provided.al2023` (Go) ou um de `java21` e `provided.al2023`
  (Java), resolvendo `${param:<nome>}` pelo stage;
- falta `go.mod` (Go) ou `build.gradle(.kts)` (Java);
- `custom.nxServerless.goPackage` aponta para um pacote sem `main.go`;
- falta o artefato de `package.artifact` (em Go, `.bin/bootstrap.zip` por
  padrão) em deploy ou package.

A remoção em `prod` é bloqueada: o target `remove` não tem configuration
`prod` e o `pre-remove` recusa o stage. O `remove` não repassa argumentos ao
CLI, para que um `--stage` extra não troque o stage validado.

O `deploy -c prod` só roda com `CI=true` ou `NX_SERVERLESS_ALLOW_PROD_DEPLOY=1`. O
guard (`PROD_DEPLOY_GUARD`, em `src/core/target-builders.ts`) vai no comando da
configuration `prod` do `deploy`: o `pre-deploy` é cacheado e o `package` também
o usa, então ele não serve de portão.

### go-build

Compila com `GOOS=linux CGO_ENABLED=0 go build -buildvcs=false -trimpath -tags
lambda.norpc -ldflags "-s -w"` e grava `.bin/bootstrap.zip` com data fixa e o
bit de execução, então o artefato é reprodutível.

## Generators

```bash
pnpm nx g ./tools/serverless:service-go payments --type=sqs --architecture=arm64
pnpm nx g ./tools/serverless:service-go activity-worker --type=worker
pnpm nx g ./tools/serverless:service-java access
pnpm nx g ./tools/serverless:service-java board-consumer --type=dynamodb-stream --service=board
pnpm nx g ./tools/serverless:service-java run-worker --type=worker --service=run
```

Tipos: `http` (HTTP API), `sqs` (fila com DLQ), `scheduled` (EventBridge) e
`worker` (serviço só de container) no `service-go`; `http`, `dynamodb-stream`
(consumidor do DynamoDB Streams) e `worker` (aplicação só de container) no
`service-java`. Os serviços de Lambda vão para `apps/backend/<nome>`, com `frameworkVersion: '4'`,
`stage: ${opt:stage, 'local'}` e parâmetros em
`${ssm:/process-platform/<stage>/<região>/<serviço>/<recurso>/<atributo>, <padrão>}`.

O código separa o núcleo do runtime, para que o mesmo serviço possa ir para a
Lambda e, no futuro, para container:

- Go: o caso de uso fica em `internal/core/` e o ponto de entrada em
  `cmd/<nome>/`. Com `AWS_LAMBDA_RUNTIME_API` definida, ele chama
  `lambda.Start`; sem ela, sobe `net/http` na porta `PORT` (padrão `8080`),
  com health check em `GET /health`.
  No tipo `http`, o mesmo router atende a Lambda pelo
  `aws-lambda-go-api-proxy`. O manifesto declara
  `custom.nxServerless.goPackage: cmd/<nome>`, que o `build` compila; sem a
  chave, o plugin usa o único `cmd/*/main.go` ou a raiz.
- Java: o caso de uso fica em `core/`, um projeto Gradle em Java puro
  (`<nome>-core`), e a aplicação Quarkus em `src/`. O runtime é escolhido no
  build, com `-Pruntime=lambda` (padrão) ou `-Pruntime=container`. O gerador
  inclui os dois projetos no `settings.gradle` da raiz e cria o `project.json`
  de cada um.
- Nas duas linguagens, os entrypoints logam em JSON no stdout, com o nível de
  `LOG_LEVEL`, e o núcleo não loga.

Targets de deploy para ECS, EKS ou EC2 ainda não existem.

No tipo `sqs`, a opção `--queue` define o dono da fila
([ADR 0004](../../docs/adr/0004-serverless-e-terraform.md)):

- `external` (padrão): a fila e a redrive policy são do Terraform (ou, no
  local, do bootstrap do Floci). O serviço só declara o gatilho e lê
  `${ssm:/process-platform/${sls:stage}/${aws:region}/<serviço>/queue/arn}` e
  `.../queue/url`; o deploy falha se o contrato não existir. Com
  `--queueParam=<domínio>/<recurso>` o serviço lê outro contrato, por exemplo
  `--queueParam=shared/sample-events-queue` para consumir a fila compartilhada
  semeada no Floci.
- `owned`: o `serverless.yml` cria a fila e a DLQ. Só para fila descartável de
  um único consumidor, porque o `remove` apaga a fila e as mensagens.

Sem `--skipPackageJson`, os generators adicionam o `serverless` ao
`package.json` da raiz. O generator Go roda `go mod tidy` ao final, salvo com
`--skipGoModTidy`. Os dois formatam a pasta gerada com o Biome do workspace no
fim, salvo com `--skipFormat`.

O generator Java roda o Gradle ao final, pelo wrapper da raiz e em três
execuções: `spotlessApply` da aplicação e do núcleo, `resolveAndLockAll
--write-locks` dos dois e o mesmo com `-Pruntime=container`, que grava o
`gradle-container.lockfile`. `--skipGradle` desliga as três; se uma falhar, o
gerador avisa qual comando rodar à mão e o serviço continua gerado. O pacote
Java é `<basePackage>.<nome sem hífens>` (`--basePackage`, padrão
`dev.processplatform`), e um nome que vira palavra reservada do Java é recusado.
Nos tipos `http` e `dynamodb-stream`, o gerador não cria `Dockerfile` nem os
targets `docker:*`; o `worker` cria (abaixo).

No `service-go`, o tipo `worker` cria um serviço Go só de container
([ADR 0008](../../docs/adr/0008-adapters-de-runtime.md)), em
`apps/backend/<nome>`, com módulo próprio e sem `serverless.yml`, sem a lib da
Lambda e sem o Serverless Framework na raiz; as opções da Lambda
(`--architecture`, `--memorySize` e `--timeout`) não se aplicam. O
`cmd/<nome>` lê e valida o ambiente num ponto só (`config.go`), sobe o
`GET /health` na `PORT`, roda o laço do worker (`worker.go`, a trocar pelo
consumidor real) e, no `SIGTERM`, drena o trabalho e fecha o health por último;
`<nome> health` é o health check do orquestrador pelo próprio binário, porque a
imagem distroless não tem shell nem `curl`. O `internal/core` nasce com um
exemplo mínimo testado. O gerador cria também o `Dockerfile` (multi-estágio,
`golang:1.26-alpine` e `gcr.io/distroless/static-debian12:nonroot` fixados por
digest, `CGO_ENABLED=0`, UID 65532) e, no `project.json`, os targets `test`
(`go test -race -coverprofile=coverage.out`), `lint` (`gofmt` e `go vet`, como os serviços Go
inferidos), `build` (binário estático em `.bin/<nome>`) e os mesmos
`docker:build`, `docker:push-floci` e `docker:run` do `worker` Java (o
`docker:run` sobe o worker no Floci, como descrito abaixo).

No `service-java`, o tipo `dynamodb-stream` cria a aplicação Quarkus separada
de gatilhos não HTTP de um serviço Java que já existe
([ADR 0008](../../docs/adr/0008-adapters-de-runtime.md)), sem núcleo próprio:
`--service=<serviço>` é obrigatório (o `<serviço>-core` precisa existir), o
nome começa por `<serviço>-` e a pasta padrão é
`apps/backend/<serviço>/<resto do nome>`, com o pacote
`<basePackage>.<cada palavra do nome>` (`board-consumer` vira
`dev.processplatform.board.consumer`). Ele gera o `StreamHandler` (handler de lote
que para no primeiro registro que falha e devolve `batchItemFailures`), o
`ChangeRecord`, a porta `Changes` e um `LoggedChanges` de partida, em
`adapters/in/stream/`, só com `quarkus-amazon-lambda` (sem `-Pruntime`). O
`serverless.yml` lê o ARN do stream do contrato SSM
(`--streamParam=<domínio>/<recurso>`, padrão `<serviço>/table`), começa em
`LATEST`, com lotes de 100, 5 tentativas, divisão do lote e
`ReportBatchItemFailures`, e cria a fila de falhas do gatilho, que é da função
pela regra 5 do ADR 0004. O timeout padrão é 60 s. O Gradle roda duas vezes:
`spotlessApply` e `resolveAndLockAll --write-locks`, só da aplicação.

No `service-java`, o tipo `worker` cria a aplicação de container de um serviço
Java que já existe ([ADR 0008](../../docs/adr/0008-adapters-de-runtime.md)),
com as mesmas regras de nome, pasta e pacote do `dynamodb-stream`
(`--service=<serviço>` obrigatório, sobre o `<serviço>-core`; `run-worker`
vira `apps/backend/run/worker` e `dev.processplatform.run.worker`). Ela não tem
extensão de Lambda, `serverless.yml` nem rota HTTP de domínio: só o
`quarkus-smallrye-health`, os logs JSON e o `WorkerLifecycle` em `config/`
(partida, parada e prontidão, que cai no `SIGTERM` enquanto o trabalho drena).
O gerador cria também o `Dockerfile` (fast-jar em JVM, Gradle dentro da
imagem, bases fixadas por digest, UID 10001, `exec java` como PID 1) e os
targets `docker:build` e `docker:push-floci` (publica a imagem no ECR do Floci,
pelo `tools/container/image.sh`, [guia](../../docs/guides/imagens-de-container.md))
e `docker:run` no `project.json`. O `docker:run` não roda a imagem no host:
depende do `docker:push-floci` e aplica o env `services` do Terraform
(`pnpm nx run infra-local-services:apply`), onde o worker sobe como serviço ECS
do Floci, registrado em `infra/terraform/envs/local/services/services.auto.tfvars`
([ADR 0050](../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)).
As opções `streamParam`, `memorySize` e `timeout` não se aplicam, e o
Serverless não entra no `package.json` da raiz. O Gradle roda duas vezes, como
no `dynamodb-stream`, só da aplicação.

### Lib Java

```bash
pnpm nx g ./tools/serverless:lib-java rest-errors
```

O `lib-java` cria uma lib Java compartilhada em `packages/<nome>`
([ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)): o projeto
Gradle `:<nome>`, incluído no `settings.gradle` da raiz, e o projeto Nx de
mesmo nome, com as tags `type:lib`, `scope:shared` e `stack:java`. O
`build.gradle` da lib fica só com as dependências dela, porque o da raiz já
aplica o `java-library`, o Spotless, o JaCoCo e o lock. A lib nasce com uma
classe de exemplo e o teste dela, para trocar pelo código de verdade, e com um
README que mostra como usá-la (`implementation project(':<nome>')`). O
`.gitignore` da lib deixa fora do git o `build/` do Gradle e o `bin/` que o
compilador da IDE grava.

Cada palavra do nome vira um segmento do pacote Java:
`rest-errors` gera `<basePackage>.rest.errors` (`--basePackage`, padrão
`dev.processplatform`). Nome com palavra que não começa por letra, ou que é
reservada do Java, é recusado. Ao final, o gerador roda pelo wrapper da raiz o
`spotlessApply` e o `resolveAndLockAll --write-locks` da lib; `--skipGradle`
desliga os dois. Depois, formata a pasta da lib com o Biome do workspace, salvo
com `--skipFormat`.

## Chamando a HTTP API no Floci

O Floci expõe a HTTP API de um serviço em
`http://localhost:4566/_aws/execute-api/<apiId>/$default/<rota>` (ou em
`http://<apiId>.execute-api.localhost.localstack.cloud:4566/<rota>`). O
`apiId` sai de `GET http://localhost:4566/v2/apis`, pelo nome
`local-<serviço>`.

## Por que o `SLS_AWS_SDK=3`

O Serverless 4.46 resolve as variáveis (`${ssm:}`, `${aws:accountId}` e, pelos
ADRs do projeto de referência, `${cf:}` e `${s3:}`) com o AWS SDK v3, que
respeita `AWS_ENDPOINT_URL`; por isso a configuration `floci` injeta essa
variável. O deploy (CloudFormation e S3) usa o AWS SDK v2 por padrão, que a
ignora e mandaria a chamada à AWS real (`The security token included in the
request is invalid`); a configuration `floci` liga também o `SLS_AWS_SDK=3`,
que leva o deploy para o SDK v3. Até 21/12/2026, o plugin
`serverless-localstack` fazia esse redirecionamento; ele saiu porque trazia o
AWS SDK v2 e versões vulneráveis do `adm-zip` e do `uuid` (GH-83).

## Cache de inferência

Os targets inferidos ficam em cache em `.nx/workspace-data`, com chave nos
arquivos do serviço, nas opções do plugin e no código do próprio plugin. Mudar
um comando ou uma flag em `tools/serverless/src` invalida o cache sem precisar
de `nx reset`.

## Próximos passos

- **`golangci-lint` no Go**: o `lint` atual cobre só `gofmt` e `go vet`. O
  passo seguinte é trocar o comando por `golangci-lint run` com um
  `.golangci.yml` na raiz, o que exige instalar a ferramenta no ambiente local
  e no CI.
- **Tipos `sqs` e `scheduled` no `service-java`**: hoje ele gera o `http` e o
  `dynamodb-stream`, porque não há modelo Java de fila nem de agendamento no
  repositório. O primeiro serviço Java de fila ou agendado define o modelo,
  que então vira template, de preferência como outra função da aplicação de
  gatilhos não HTTP.
- **Imagem de container nos tipos `http` e `dynamodb-stream`**: só o
  `worker` nasce com `Dockerfile` e os targets `docker:*`. O serviço HTTP que
  for para container reaproveita o modelo do `worker`.
- **Driver de fila no template do `worker`**: o laço de long-polling do SQS
  nasceu à mão no `run-worker` (`adapters/in/queue`); o segundo worker de fila
  o leva para o template.

## Testes

```bash
pnpm nx test nx-serverless
pnpm nx typecheck nx-serverless
pnpm nx lint nx-serverless
```
