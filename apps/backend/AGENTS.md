# apps/backend: instruções para agentes

Serviços de backend, todos no mesmo nível ([ADR 0026](../../docs/adr/0026-apps-agrupados-em-backend-e-frontend.md)): o `backoffice-bff` (Go), o BFF que cuida da sessão do painel, o `access` (Java com Quarkus), a API de autorização, e os serviços de quadros e processos `board`, `process`, `run` e `task` (Java com Quarkus, [ADR 0030](../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md)), por ora só com a rota mínima. O `assistance` é a API da operação assistida, em Java com Quarkus, com o `assistance-consumer`, que responde os pedidos pela fila ([ADR 0065](../../docs/adr/0065-operacao-assistida-e-porta-de-inferencia.md)). O `integration` é o serviço de integrações, em Java com Quarkus: administra os webhooks de saída, faz a entrega assinada e recebe eventos de fora (cria cartão ou sinaliza uma execução) com o token de máquina de cada integração ([ADR 0048](../../docs/adr/0048-servico-de-integracoes-webhooks-e-entrada-externa.md)). O `activity-worker` (Go) é o worker das atividades automáticas do Temporal, em container ([ADR 0044](../../docs/adr/0044-atividades-automaticas-e-conectores-no-worker-go.md)), e a conferência de campo por API, em Lambda com o mesmo binário ([ADR 0054](../../docs/adr/0054-conferencia-de-campo-por-api-externa.md)). Cada serviço Java tem o seu `-core`. O domínio é Java com Quarkus, workers e conectores são Go, o `integration` (webhooks de saída, que não são atividade de processo) é Java ([ADR 0048](../../docs/adr/0048-servico-de-integracoes-webhooks-e-entrada-externa.md)), e não há serviço em TypeScript ([ADR 0027](../../docs/adr/0027-linguagens-do-backend-de-processos.md)). Este arquivo vale para todos os serviços; o serviço que tem regra só dele a guarda no próprio `AGENTS.md` (hoje, o `access`, o `assistance` e o `integration`). As convenções gerais estão no [`AGENTS.md`](../../AGENTS.md) da raiz e não se repetem aqui.

## Assets de IA deste escopo

- Rules (`.agents/rules/`, carregam pelos `paths:`): `services-go` (Go), `services-java` (Java com Quarkus), `services-errors` (erros no núcleo e nos entrypoints, em qualquer linguagem) e `services-bff` (o que cabe num BFF, o que cabe numa API de domínio e como manter o provedor de identidade trocável).
- Skills (`.agents/skills/`): `skill-go`, `skill-go-http-patterns`, `skill-go-db-patterns`, `skill-go-queue-patterns`, `skill-go-testing`, `skill-ddd` e `skill-error-handling`.

## Serviço novo e `serverless.yml`

- Serviço novo nasce do generator do plugin local: `pnpm nx g ./tools/serverless:service-java <nome>` (tipo `http`), que gera a aplicação Quarkus e o `<nome>-core` e inclui os dois no `settings.gradle` (as regras de Java, Gradle e Spotless estão na rule `services-java`), ou `pnpm nx g ./tools/serverless:service-go <nome> --type=http|sqs|scheduled|worker` (o `worker` nasce só container, sem `serverless.yml` nem Lambda; referência: `activity-worker`, que ganhou uma Lambda depois, pelo ADR 0054). O consumidor do DynamoDB Streams de um serviço Java que já existe nasce de `pnpm nx g ./tools/serverless:service-java <serviço>-<nome> --type=dynamodb-stream --service=<serviço>`, em `apps/backend/<serviço>/<nome>` e sobre o `<serviço>-core` (referência: `board-consumer`), e o worker em container (aplicação Quarkus sem Lambda, com `Dockerfile`), de `--type=worker --service=<serviço>` (referência: `run-worker`, o worker do Temporal). Rode com `--dry-run` antes. Detalhes no [guia](../../docs/guides/servico-serverless.md).
- Todo `serverless.yml` declara `custom.nxServerless` (linguagem e tipo); sem isso o plugin não infere os targets.
- Dono de cada recurso, pela regra do [ADR 0004](../../docs/adr/0004-serverless-e-terraform.md): o `serverless.yml` declara só o que pertence 1:1 à Lambda e pode morrer com ela. No tipo `sqs`, o gerador usa `--queue=external` por padrão (o serviço só declara o gatilho e lê ARN e URL da fila do SSM); `--queue=owned` cria fila e DLQ no serviço e só serve para fila descartável de um único consumidor. No `dynamodb-stream`, a tabela e o stream são do Terraform (o serviço lê o ARN do stream do SSM), e a fila de falhas do gatilho, que guarda só a posição dos lotes que esgotaram as tentativas, é do `serverless.yml`.

## Núcleo e entrypoints ([ADR 0008](../../docs/adr/0008-adapters-de-runtime.md))

| Camada                          | Java                                                    | Go               | Pode importar                                                                                                                                |
| ------------------------------- | ------------------------------------------------------- | ---------------- | -------------------------------------------------------------------------------------------------------------------------------------------- |
| Núcleo (domínio e casos de uso) | `core/` (projeto `<serviço>-core`)                      | `internal/core/` | Só a linguagem e outros arquivos do núcleo; em Java, também o Mutiny ([ADR 0022](../../docs/adr/0022-mutiny-no-nucleo-dos-servicos-java.md)) |
| Entrypoints                     | `src/` (aplicação Quarkus: recurso JAX-RS e `UseCases`) | `cmd/<serviço>/` | O núcleo e a biblioteca de runtime (Lambda, HTTP)                                                                                            |

- **OBRIGATÓRIO**: domínio e casos de uso **puros**. O núcleo não importa framework de runtime (`net/http`, `aws-lambda-go`, Quarkus), SDK da AWS nem lê o ambiente (`os.Getenv`, `System.getenv`). O entrypoint traduz evento ou requisição, chama o caso de uso e traduz o resultado.
- Entrypoints finos por runtime, com detecção por `AWS_LAMBDA_RUNTIME_API` (referência: `backoffice-bff/cmd/backoffice-bff/runtime.go`, que escolhe Lambda ou HTTP). O Go tem o modo HTTP na partida, e o Quarkus escolhe o runtime **no build** (`-Pruntime=lambda`, o padrão, ou `-Pruntime=container`).
- Contrato de execução: `PORT`, health em `/health`, logs JSON no stdout, shutdown gracioso no `SIGTERM`, serviço stateless e configuração por variável de ambiente e SSM. Consumidor de fila tem dois drivers (lote na Lambda, long-polling no container) sobre o **mesmo** caso de uso. O consumidor do DynamoDB Streams tem por ora só o driver de lote da Lambda; o caso de uso fica no núcleo, pronto para o driver de container quando o serviço sair da Lambda.
- Formato mínimo do log (Go e Quarkus): `time`, `level` em minúsculas, `message` e `requestId`, quando houver; o `requestId` vem do logger. No Go, é o id da invocação da Lambda ou, no container, o `X-Request-Id`; nas APIs Java que usam a lib `rest-errors`, é sempre o `X-Request-Id`, e a lib o repassa a cada API chamada. O cabeçalho só vale com até 64 letras, números, pontos, hífens ou sublinhados; fora disso, ou sem ele, o id é gerado. Campo fora da lista de chaves seguras do logger de Go sai como `[redacted]`. No Quarkus a chave de tempo é renomeada, o nível sai em maiúsculas e o id fica em `mdc.requestId`; nas mensagens, o mesmo valor segue como `mdc.operationId`.
- Uma linha `request_completed` por pedido atendido, com método, rota como modelo, status e duração, e sem query, token nem valor do caminho: nas APIs Java ela vem da lib `rest-errors`, e o serviço que a usa não escreve a dele (o gerador ainda não põe a lib: acrescente-a no `build.gradle` da API nova). Cliente REST que chama outra API leva `@RegisterClientHeaders`, que repassa o id.
- Trace é opcional, desligado sem o endereço `observability/otlp/endpoint` no SSM ([ADR 0052](../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md)): no Go, só o entrypoint instrumenta; em Java, a API leva a lib `tracing` no `build.gradle` e a variável `OTEL_EXPORTER_OTLP_ENDPOINT` no `serverless.yml` (o gerador do tipo `http` já as põe). Rota chamada de fora entra em `processplatform.tracing.untrusted-paths`, e cliente HTTP para terceiro usa `TracingPolicy.IGNORE`. Nenhum núcleo importa OpenTelemetry. O span sai do serviço já limpo pelas libs `tracing` (Java) e `go-tracing` (Go): só passam os atributos de `packages/contracts/telemetry/span-attributes.json`, e o Collector confere a mesma lista. Atributo novo entra nesse arquivo, e nunca só no Collector.
- Corpo de erro HTTP (template Go e `access`): `{"error":{"code","message","requestId"}}`, com `code` estável, mensagem em PT-BR segura para exibir e o detalhe só no log; o 500 é `internal` com `Erro interno`, e o `requestId` é o mesmo do log. Na entrada inválida (400, `invalid_input`) e nos valores que o esquema de um recurso recusa (422, como o `invalid_card_fields` do `board`), o corpo pode trazer também `fields`, a lista de `{"name","message"}` dos campos recusados; nos outros erros, `fields` não aparece (referência: a lib `rest-errors`, que escreve o corpo nos serviços Java, e o `ErrorMapper` do `access`; [ADR 0034](../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)). Em Go, o `writeError` do `runtime.go` o escreve, e os testes do template o fixam.
- Dependência de infraestrutura entra no núcleo como **porta** (interface ou `type` de função) e é montada no entrypoint. Sem container de DI no núcleo.
- Serviço não importa outro serviço. O que dois serviços compartilham vira lib em `packages/` (gerador do Nx; em Java, `pnpm nx g ./tools/serverless:lib-java <nome>`) ou recurso do Terraform em L2.
- **Serviço pode consultar serviço; operação entre eles, só por mensagem** ([ADR 0024](../../docs/adr/0024-consulta-entre-servicos-e-operacoes-por-mensagem.md)). Consulta é leitura síncrona, sem efeito, com prazo, endereço pelo SSM e sem ciclo; o que muda estado no outro serviço vai como comando ou evento, pela outbox. Detalhe na skill `skill-architecture-patterns`.
- Configuração: leia o ambiente em **um** ponto do entrypoint, valide na partida e falhe cedo se faltar item obrigatório. Não logue a configuração.

## Estrutura

```text
<svc>/ (Go)
  serverless.yml                declara custom.nxServerless
  internal/core/                núcleo puro, com *_test.go ao lado
  cmd/<svc>/                    main, runtime e router
```

O worker Go (`--type=worker`) não tem `serverless.yml`: o `cmd/<svc>/` traz `config.go`, `runtime.go` (health e `SIGTERM`) e a montagem do motor, e o `Dockerfile` fica na pasta do serviço. O Java tem a estrutura na rule `services-java`: aplicação Quarkus em `src/` e núcleo puro no projeto `core/`.

## Imagens de container

Detalhes e decisões no [guia](../../docs/guides/imagens-de-container.md).

- Hoje têm imagem OCI o `run-worker` (o worker do Temporal, [ADR 0029](../../docs/adr/0029-motor-de-execucao-temporal-auto-hospedado.md)) o `activity-worker` (Go em distroless, sem shell: a saúde é checada pelo subcomando `/activity-worker health`, e não por `curl`) e o `backoffice-bff`, em modo HTTP no ambiente local ([ADR 0050](../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)); fora daqui, o painel também tem a dele. O serviço que for para container ganha um `Dockerfile` na própria pasta.
- Declare e use os targets do Nx `docker:build`, `docker:run` e `docker:push-floci` (este publica no ECR do Floci, no repositório `process-platform-<projeto>`). O `docker:run` publica a imagem e aplica o env Terraform que a roda no ECS (`infra-local-services` nos workers, `infra-local-access` no `access`, `infra-local-backoffice` no BFF): nada roda no host ([ADR 0050](../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)). O ciclo de desenvolvimento é `pnpm nx deploy <projeto>` na Lambda e `pnpm nx docker:run <projeto>` no worker de container e no `access`; `quarkusDev`, `quarkusRun` e `quarkusRemoteDev` recusam. Não rode `docker build` direto: o `@nx/docker` inferiria o contexto errado, e os `project.json` o sobrescrevem.
- O contexto do build é a raiz do workspace, com o `.dockerignore` da raiz. A tag é única, de `bash tools/container/image-tag.sh`, e serve para build, push e Terraform: a imagem é construída uma vez e promovida sem rebuild ([ADR 0008](../../docs/adr/0008-adapters-de-runtime.md)).

## Performance

Lambda:

- Inicialização **fora do handler**: cliente do SDK, conexão e configuração são criados uma vez e reaproveitados entre invocações.
- Artefato enxuto: só o SDK da AWS dos serviços usados, sem dependência só de desenvolvimento no pacote. Cold start cresce com o tamanho.
- `arm64` e memória como o gerador define (`memorySize`, `timeout` no `serverless.yml`). Mais memória também dá mais CPU: ajuste por medição.
- `timeout` da função HTTP abaixo do limite de 30 s do API Gateway (os serviços usam 29 s).
- Fila: `VisibilityTimeout` de pelo menos 6x o timeout da função, tamanho de lote e concorrência ajustados ao tipo de trabalho, e `batchItemFailures` para não reprocessar o lote inteiro.

Container (EC2, ECS, EKS):

- Serviço sem estado, com pool de conexões dimensionado por réplica e `http.Client` (ou agente HTTP) **reaproveitado**, sempre com timeout.
- Cache em memória é **por instância**: serve para dado imutável ou de TTL curto; coerência entre réplicas é problema seu.
- Shutdown gracioso no `SIGTERM` para não perder requisição durante o blue/green do ALB.

Dados: o dado é do Terraform (L2) e o serviço só consome; o resto está na rule `performance` da raiz.
