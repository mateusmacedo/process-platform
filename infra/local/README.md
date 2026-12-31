# infra/local

[![Quality gate](https://sonarcloud.io/api/project_badges/measure?project=mateusmacedo_process-platform&metric=alert_status)](https://sonarcloud.io/summary/overall?id=mateusmacedo_process-platform) [Métricas desta pasta no SonarQube Cloud](https://sonarcloud.io/code?id=mateusmacedo_process-platform&selected=mateusmacedo_process-platform%3Ainfra%2Flocal)

Ambiente AWS local do monorepo. O [Floci](https://github.com/floci-io/floci) (MIT, versão fixada em `docker-compose.yml`) é o único ambiente virtualizado: tudo que for desenvolvido aqui deve rodar igual na AWS (Lambda, API Gateway, S3, SQS, SNS, DynamoDB, SSM, Secrets Manager, Cognito, RDS).

Pré-requisitos: Docker com Compose v2 e, para os comandos de verificação, o AWS CLI v2; a sonda usa também o `jq` e o `zip`.

## Subir e parar

Os comandos rodam pelo Nx, sem cache:

```bash
pnpm nx run infra-local:up        # sobe o Floci, espera ele ficar saudável e roda o bootstrap
pnpm nx run infra-local:status    # containers, /_floci/health e a saúde do Temporal (no ECS do Floci)
pnpm nx run infra-local:logs      # segue os logs
pnpm nx run infra-local:down      # para e remove os containers, inclusive os que o Floci criou (mantém os dados)
pnpm nx run infra-local:reset     # apaga o volume de dados e sobe de novo
pnpm nx run infra-local:validate  # confere compose, scripts e .env.example sem subir nada
pnpm nx run infra-local:probe     # sonda o que o Floci executa, com o Floci no ar
```

O `up` é idempotente: pode rodar quantas vezes quiser, pois o bootstrap só cria o que ainda não existe. Sem `.env` ele usa os padrões do compose; para customizar, copie `.env.example` para `.env` (ignorado pelo git).

Antes de ligar o Floci, o `up` tira do volume as interfaces de rede que sobraram das tarefas do ECS (`scripts/prune-task-interfaces.mjs`). O Floci grava as interfaces, mas não as tarefas: cada religada deixa uma leva sem dono, até acabarem os 251 endereços da sub-rede, e a API do emulador recusa apagá-las. Por isso o script altera o arquivo `ec2-network-interfaces.json` do próprio volume:

- ele só age com `FLOCI_STORAGE_MODE=persistent` e sem container em execução montando o volume, o que confere antes de ler e antes de gravar, e não troca o arquivo que mudou nesse intervalo;
- antes de trocar o arquivo, guarda em `backups/`, no mesmo volume, a cópia e o registro do que saiu (as cópias só saem com o `reset`);
- a saída do `up` diz o que aconteceu, e uma falha da limpeza vira aviso, sem impedir a subida;
- com o Floci no ar, ele só conta as interfaces por sub-rede e, a partir de 200 numa delas, manda rodar o `down` e o `up`;
- quem liga o Floci por fora do `up` (`docker start`, `docker compose up` ou o reinício automático do container) não passa pela limpeza.

Para voltar a uma cópia, rode o `down` e, em `infra/local`, troque o carimbo pelo que a saída do `up` mostrou:

```bash
docker compose run --rm --no-deps -T \
  --volume process-platform-infra-local_floci-data:/floci-data floci-bootstrap \
  'cp /floci-data/backups/ec2-network-interfaces-<carimbo>.json /floci-data/ec2-network-interfaces.json'
```

Depois suba com `FLOCI_PRUNE_INTERFACES=false pnpm nx up infra-local`: sem a variável, o `up` tira de novo o que for de tarefa. A cada atualização da imagem do Floci, confira se o arquivo e o formato continuam os mesmos e se as tarefas continuam sem ser gravadas: se passarem a ser, a limpeza tiraria a interface de uma tarefa viva.

O `down` remove também os containers que o próprio Floci cria no namespace `process-platform` (Lambdas e o registry local do ECR), mas mantém os volumes: assim nenhum deles fica preso à rede do compose, que o `down` apaga, e o Floci os recria na próxima vez que precisar. No Floci 2.6.0, apagar um repositório do ECR exige o registry no ar, e ele só sobe com uma operação de imagem; por isso o `up` o acorda quando já existe repositório (`init/floci/02-ecr-registry.sh`). O `reset` apaga também esses volumes; as imagens voltam pelo `docker:push-floci`.

O `up` e o `reset` liberam ao Floci a montagem de pastas do host pelas tarefas do ECS (`FLOCI_SERVICES_ECS_HOST_VOLUME_ROOTS`, vinda de `FLOCI_ECS_HOST_VOLUME_ROOTS`): só a raiz do repositório, achada pelo `git rev-parse --git-common-dir`, o que cobre as worktrees em `.claude/worktrees`. É assim que a tarefa do painel em desenvolvimento enxerga o código ([ADR 0050](../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)). Uma worktree fora dessa raiz não é montável, e com o compose subido à mão, sem a variável, nenhuma pasta do host é.

## Conectar e verificar

O endpoint único fica em `http://localhost:4566`, só em loopback. As credenciais são fictícias, e o Floci não as valida:

```bash
export AWS_ENDPOINT_URL=http://localhost:4566
export AWS_ACCESS_KEY_ID=test
export AWS_SECRET_ACCESS_KEY=test
export AWS_REGION=us-east-1

aws s3 ls
aws sqs list-queues
aws ssm get-parameters-by-path --path /process-platform --recursive
curl -s http://localhost:4566/_floci/health
```

`AWS_ENDPOINT_URL` é lido pelo AWS CLI v2 e pelos SDKs atuais (JS v3, Java v2, Go v2, boto3), então os apps não precisam de configuração de endpoint no código.

A sonda (`scripts/probe-orchestration.sh`) cria recursos de prefixo `probe-`, confere o que o Floci de fato executa, e não só aceita, e apaga tudo no fim, inclusive sobras de uma rodada interrompida. Cada verificação sai como `executa`, `responde` ou `falha`, e qualquer falha devolve código diferente de zero. Rode de novo a cada atualização da imagem do Floci. Ela só aceita endpoint local (`localhost`, `127.0.0.1` ou `floci`). A verificação de `Task` com Lambda Java chama a função do `board` (variável `PROBE_JAVA_FUNCTION`, padrão `board-local-handler`): sem o `board` implantado (`pnpm nx deploy board`), ela falha.

A interface web fica em `http://localhost:4566/_floci/ui`. Na primeira visita o Floci sobe o container `floci/floci-ui` (porta 4500, só em loopback, imagem fixada por `tag@digest` no compose) e redireciona quando ele estiver pronto.

## Recursos criados no bootstrap

O container `floci-bootstrap` (AWS CLI fixado por digest) roda os scripts `init/floci/NN-*.sh` em ordem e sai. Os seeds vêm das variáveis `FLOCI_SEED_*` do `.env`, listas separadas por vírgula; variável vazia desliga o seed:

| Variável                    | Efeito                                                            | Padrão                                            |
| --------------------------- | ----------------------------------------------------------------- | ------------------------------------------------- |
| `FLOCI_SEED_BUCKETS`        | Buckets S3                                                        | `process-platform-local-uploads`                  |
| `FLOCI_SEED_QUEUES`         | Filas SQS, cada uma com DLQ `<nome>-dlq` e redrive                | `process-platform-local-sample-events`            |
| `FLOCI_SEED_TABLES`         | Tabelas DynamoDB mínimas (chave `pk`, string)                     | vazio                                             |
| `FLOCI_SEED_SSM_PARAMETERS` | Parâmetros `dominio/recurso/atributo=valor` (String, sem vírgula) | `backoffice/app/name=Process Platform Backoffice` |

Os parâmetros SSM ganham o prefixo canônico `/<LOCAL_APP>/<LOCAL_STAGE>/<AWS_REGION>/`, por exemplo `/process-platform/local/us-east-1/backoffice/app/name`. Recurso que o Floci declara não suportar (erro `UnsupportedOperation`) vira `AVISO` no log e o bootstrap continua. Qualquer outra falha de seed (rede, credencial, valor inválido em `FLOCI_SEED_*`) vira `ERRO`: os demais seeds ainda rodam e o bootstrap termina com código 1 e o resumo `N aviso(s), M falha(s)`. Cada fila tem redrive após 5 recebimentos (`FLOCI_SEED_QUEUE_MAX_RECEIVES`, inteiro de 1 a 1000) e `VisibilityTimeout` de 180 s, 6 vezes o timeout de 29 s das Lambdas. Seeds específicos de um app entram como um novo `NN-nome.sh` reaproveitando `_common.sh`.

O seed `04-ses.sh` verifica no SES a identidade de endereço do remetente fixo da plataforma, `no-reply@process-platform.local`, o único de onde o `activity-worker` envia e-mail ([ADR 0044](../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)). É o mesmo valor da variável `ses_sender_address` do `infra-local-platform`, que o publica em `platform/ses/sender-address`; o seed não publica parâmetro. O Floci 2.6.0 dá a identidade de endereço como verificada na criação e não envia de identidade de domínio; a mensagem enviada fica na caixa local, em `GET /_aws/ses`.

Enquanto não existe a camada de dados do Terraform (L2), o bucket de uploads e a fila `sample-events` são do seed. Quando ela existir, os dois mudam de dono sem mudar nome nem parâmetro SSM, para não haver dois donos ([ADR 0004](../../docs/adr/0004-serverless-e-terraform.md)).

## Parâmetros SSM publicados

Todo recurso semeado publica o próprio identificador no SSM, que é como os serviços o encontram (em vez de nomes fixos no código). O nome do recurso no SSM é o nome real sem o prefixo `<LOCAL_APP>-<LOCAL_STAGE>-`, mais o sufixo do tipo, sob o domínio `FLOCI_SEED_SSM_DOMAIN` (padrão `shared`). A publicação usa `put-parameter --overwrite`, então o `up` repete sem efeito colateral e repara parâmetros apagados.

Com os padrões, o bootstrap grava estes parâmetros (prefixo `/process-platform/local/us-east-1`), além de `/backoffice/app/name` (`Process Platform Backoffice`, de `FLOCI_SEED_SSM_PARAMETERS`):

| Parâmetro                         | Valor                                                                         |
| --------------------------------- | ----------------------------------------------------------------------------- |
| `/shared/uploads-bucket/name`     | `process-platform-local-uploads`                                              |
| `/shared/uploads-bucket/arn`      | `arn:aws:s3:::process-platform-local-uploads`                                 |
| `/shared/sample-events-queue/url` | `http://localhost:4566/000000000000/process-platform-local-sample-events`     |
| `/shared/sample-events-queue/arn` | `arn:aws:sqs:us-east-1:000000000000:process-platform-local-sample-events`     |
| `/shared/sample-events-dlq/arn`   | `arn:aws:sqs:us-east-1:000000000000:process-platform-local-sample-events-dlq` |

Por tipo de recurso, os atributos que o seed publica são:

| Tipo   | Recurso no SSM  | Atributos     |
| ------ | --------------- | ------------- |
| Bucket | `<nome>-bucket` | `name`, `arn` |
| Fila   | `<nome>-queue`  | `url`, `arn`  |
| DLQ    | `<nome>-dlq`    | `arn`         |
| Tabela | `<nome>-table`  | `name`, `arn` |

Para listar tudo: `aws ssm get-parameters-by-path --path /process-platform/local --recursive`.

## Temporal

O motor de execução de processos ([ADR 0029](../../docs/adr/0029-motor-de-execucao-temporal-auto-hospedado.md)) roda no próprio Floci, como na AWS, e não no compose: o banco Postgres no RDS do Floci (env `infra-local-data`), o servidor no ECS do Floci (env `infra-local-temporal`, com o schema, o namespace `process-platform-local` e o atributo de busca `workspaceId` criados com ele) e o endereço estável no Cloud Map, `temporal.local.process-platform.internal:7233`, que o Terraform publica em `temporal/frontend/address`. Sobe pelo `pnpm nx run infra-local:local:provision`, depois do espelho das imagens (`pnpm nx run infra-local-temporal:images:push-floci`; ordem no [guia](../../docs/guides/ordem-de-implantacao.md)).

O nome do Cloud Map só resolve pelo DNS da VPC, que as tarefas do ECS usam e o host não. Do host:

```bash
bash infra/local/scripts/temporal-address.sh           # ip:porta da tarefa do servidor, lido no Cloud Map
bash infra/local/scripts/temporal-cli.sh workflow list # CLI do Temporal (imagem admin-tools) na rede process-platform-floci
TEMPORAL_NAMESPACE=outro bash infra/local/scripts/temporal-cli.sh operator namespace describe
```

O host Linux alcança o IP da tarefa, porque roteia para as redes do Docker; no Docker Desktop, não. Não há interface web do Temporal no ambiente local; a consulta é pela CLI (`scripts/temporal-cli.sh`), um cliente de uso único.

Duas opções do compose servem ao Temporal e valem para todo o Floci: `FLOCI_SERVICES_RDS_ENDPOINTS_IN_VPC`, que faz cada instância do RDS responder no próprio endereço da VPC, com o nome do RDS e a porta pedida (só tarefas na VPC e o host o alcançam), e `FLOCI_SERVICES_ECS_SHARED_TASK_NETWORK`, que põe os containers de uma tarefa numa rede só, como no Fargate (o IP da tarefa passa a ser o do container auxiliar `floci-aws-process-platform-netns-<tarefa>`).

A borda do painel usa uma: `FLOCI_SERVICES_CLOUDFRONT_ALLOWED_PRIVATE_ORIGIN_HOSTS`, com o nome da origem (`panel-origin.localhost.floci.io`). O CloudFront do Floci recusa origem em endereço privado, e esse nome é o próprio Floci.

## Rede e `FLOCI_HOSTNAME`

O painel, compilado ou em desenvolvimento (`next dev`), e o `backoffice-bff` rodam como tarefas do ECS do Floci ([ADR 0050](../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)); nada sobe no host, que só roda clientes (CLI, testes e navegador). As Lambdas e as tarefas rodam em containers criados pelo Floci, na rede `process-platform-floci`. `FLOCI_HOSTNAME` fica vazio de propósito:

- Com `FLOCI_HOSTNAME=floci`, URLs devolvidas pelo Floci (como a `QueueUrl` do SQS) viram `http://floci:4566/...`, nome que o host não resolve.
- Vazio, o host recebe `http://localhost:4566/...`, e as Lambdas recebem `AWS_ENDPOINT_URL=http://localhost.floci.io:4566`, que o DNS embutido do Floci resolve para o próprio container dentro da rede. Testado com uma Lambda `nodejs22.x` que alcançou `/_floci/health` e enviou mensagem ao SQS.

Limitação: uma URL gerada por dentro de uma Lambda (como um presigned) aponta para `localhost.floci.io` e não serve para o navegador. Um container próprio que precise falar com o Floci deve entrar na rede `process-platform-floci` e usar `http://floci:4566`.

Um ALB criado no Floci (por exemplo, pelo Terraform) abre o socket do listener dentro do container do Floci. O compose publica o listener HTTPS da porta 443 em `127.0.0.1:${FLOCI_ALB_HTTPS_PORT}` (padrão `8443`) e o HTTP da porta 80, que só redireciona para o HTTPS, em `127.0.0.1:${FLOCI_ALB_HTTP_PORT}` (padrão `8088`). O listener HTTPS do painel, da porta 3000, sai em `127.0.0.1:${FLOCI_PANEL_HTTPS_PORT}` (padrão `3000`) e é a origem do navegador, `https://localhost:3000` ou, pelo nome da borda, `https://backoffice.localhost:3000`; mudar a porta pede a mesma no `backoffice_url` do `infra-local-platform`. Como o Floci serve todos os ALBs por um único socket por porta, a requisição escolhe a regra pelo cabeçalho `Host` ou pelo path. O certificado do ALB do Terraform é autoassinado para `localhost` e `backoffice.localhost`; o curl confia nele pelo output do env `platform` ([ADR 0014](../../docs/adr/0014-meta-de-seguranca-a-antecipa-https-e-logs-do-alb.md)). Com um serviço de container registrado no env `services` (hoje não há nenhum), a chamada fica assim:

```bash
TF_DATA_DIR=tmp/terraform/infra-local-platform terraform -chdir=infra/terraform/envs/local/platform output -raw alb_certificate_pem > tmp/alb-ca.pem
curl -s -o /dev/null -w '%{http_code}\n' --cacert tmp/alb-ca.pem -H 'Host: <serviço>.process-platform.local' https://localhost:8443/health
curl -s -o /dev/null -w '%{http_code}\n' --cacert tmp/alb-ca.pem https://localhost:8443/<serviço>
```

Além das portas 443, 80 e 3000, listener em outra porta não é publicado: acrescente a porta em `docker-compose.yml`, ou chame de dentro da rede `process-platform-floci` (`http://floci:<porta>`). A mudança de porta só vale depois de recriar o container (`pnpm nx run infra-local:up`).

`FLOCI_LAMBDA_HOT_RELOAD=true` habilita criar funções com `S3Bucket=hot-reload` e `S3Key=<caminho absoluto no host>`, para o Floci montar o código direto do disco sem empacotar um zip.

As funções ficam quentes para o painel não esperar uma partida a frio a cada tela. Quatro variáveis, com o padrão no `docker-compose.yml`, controlam isso:

| Variável                                  | Padrão | O que faz                                        |
| ----------------------------------------- | ------ | ------------------------------------------------ |
| `FLOCI_LAMBDA_IDLE_TIMEOUT`               | `3600` | Segundos que uma instância parada continua no ar |
| `FLOCI_LAMBDA_INIT_TIMEOUT`               | `60`   | Segundos que uma instância tem para subir        |
| `FLOCI_LAMBDA_WARM_POOL_MAX_PER_FUNCTION` | `8`    | Instâncias paradas guardadas por função          |
| `FLOCI_LAMBDA_WARM_POOL_MAX_TOTAL`        | `40`   | Instâncias paradas guardadas no total            |

Com o ambiente cheio, as funções chegam perto de 6 GB de memória. Numa máquina com menos memória livre, reduza o total ou o tempo parado.

## Serviço de teste

O [`sample-stock`](./sample-stock/README.md) é um serviço HTTP pequeno, implantado como Lambda no próprio Floci, com um contrato OpenAPI e um WSDL para importar num processo. Ele é o destino das conferências da operação importada (`http.operation` e `soap.call`), porque responde com sucesso, com erro declarado, com falha temporária e com resposta grande. Não sobe no bootstrap: implante-o com `pnpm nx run sample-stock:deploy`.

## Limitações conhecidas

- **IAM não é aplicado.** Por padrão o Floci aceita qualquer chamada e não avalia policies: uma permissão faltando passa aqui e falha na AWS. Valide as policies fora do emulador.
- **CloudFormation aceita tipos não suportados em silêncio.** Um recurso sem implementação no Floci é "stubado": a stack chega a `CREATE_COMPLETE` sem criar nada (só um `WARN` no log do Floci). `FLOCI_CFN_ALLOW_STUBS=false` faz a stack falhar nesse caso.
- **O socket Docker equivale a root no host.** O Floci monta `/var/run/docker.sock` para criar os containers de Lambda, RDS e do console. Use só em máquina de desenvolvimento.
- **O console web não tem autenticação** e controla todos os serviços, por isso as portas 4566 e 4500 só publicam em `127.0.0.1`.
- A porta 4566 é fixa, então apenas uma instância do Floci roda por máquina; pare o Floci de outros projetos antes de subir este.
- O Floci emula parte do comportamento da AWS: limites, consistência e erros podem diferir. Teste em uma conta AWS real antes de promover.
