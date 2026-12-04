# process

Serviço de definições de processo: rascunho com revisão, catálogo de nós, validação do grafo, simulação e versões publicadas, o grafo imutável que o motor lê ([ADR 0030](../../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md)), em Java 21 com Quarkus, acionado pelo API Gateway (HTTP API). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

Hoje o serviço tem só a rota mínima da fundação, que fixa a autenticação, o workspace na rota e o formato da lista; as capacidades nascem nas entregas que as usam.

## Rotas

| Rota                                         | O que faz                                                         |
| -------------------------------------------- | ----------------------------------------------------------------- |
| `GET /health`                                | Health, sem token                                                 |
| `GET /v1/workspaces/{workspaceId}/processes` | Página vazia (`items` e `nextCursor`), só com access token válido |

Toda rota `/v1` exige o access token (`Bearer`), validado pelo `quarkus-oidc` com o emissor, as chaves e os claims exigidos lidos da configuração ([ADR 0033](../../../docs/adr/0033-isolamento-por-workspace-e-autorizacao-nos-servicos.md)); sem ele, `401`.

## Erros

O corpo comum dos serviços (`AGENTS.md` de `apps/backend`), `{"error":{"code","message","requestId"}}` com `fields` só em `invalid_input`, é escrito pela lib [`rest-errors`](../../../packages/rest-errors/README.md) ([ADR 0034](../../../docs/adr/0034-lib-java-do-corpo-de-erro-http.md)). O `ErrorMapper` do serviço só traduz os `code` do núcleo (`ProcessError`): `invalid_input` (400), `forbidden` (403), `not_found` (404) e `conflict` (409). A entrada inválida e a falha inesperada ficam com a lib; a falha inesperada vira `internal` (500) e vai para o log uma vez. O `401` vem do `quarkus-oidc`, sem corpo, como no `access`.

## Contrato

O OpenAPI é gerado das rotas e versionado em `openapi/openapi.yaml` ([ADR 0031](../../../docs/adr/0031-contratos-entre-linguagens.md)); o `openapi.json` sai junto e fica fora do git. Só o build grava o contrato (`pnpm nx build process`); os testes não gravam, porque o gerariam com o emissor de teste.

## Configuração

| Variável                | Para quê                                       |
| ----------------------- | ---------------------------------------------- |
| `PROCESS_OIDC_URL`      | Endereço pelo qual o serviço alcança o emissor |
| `PROCESS_JWT_ISSUER`    | Emissor esperado no `iss` do token             |
| `PROCESS_JWT_CLIENT_ID` | `client_id` exigido no token                   |
| `LOG_LEVEL`             | Nível do log (padrão `INFO`)                   |

## Estrutura

São dois projetos Gradle, que viram dois projetos do Nx, com os pacotes da rule `services-java` de `apps/backend`:

- `process-core` (`core/`): o domínio e os casos de uso, sem Quarkus no classpath. O erro do serviço, `ProcessError`, com `code` estável, fica na raiz do núcleo; as camadas `domain/model`, `domain/port/out` e `application/service`, ainda vazias, ficam direto no pacote do núcleo (`dev.playground.process.core`).
- `process` (`src/`): a aplicação Quarkus. A rota e a tradução de erro ficam em `adapters/in/rest`; `adapters/out/persistence` e `config` ainda estão vazios.

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`.

## Adapter de runtime

O runtime é escolhido no build, com `-Pruntime=`:

| Valor             | Artefato                            |
| ----------------- | ----------------------------------- |
| `lambda` (padrão) | `build/function.zip`                |
| `container`       | `build/quarkus-app/quarkus-run.jar` |

```bash
./gradlew :process:quarkusBuild -Pruntime=container
PORT=8080 java -jar apps/backend/process/build/quarkus-app/quarkus-run.jar
curl -i localhost:8080/health
```

## Comandos

```bash
pnpm nx run-many -t test -p process process-core
pnpm nx run-many -t spotlessCheck -p process process-core
pnpm nx build process     # zip JVM, para o Floci
pnpm nx deploy process    # deploy no Floci
pnpm nx smoke process     # health, 401 sem token e 200 com token de verdade, no Floci
```

O `build` usa a configuration `floci` (JVM, `java21`) por padrão e o build nativo nos stages `dev`, `homolog` e `prod`.

## Dependências

Cada projeto tem o próprio lock (`gradle.lockfile`), e o modo container tem o `gradle-container.lockfile`. Depois de mudar uma dependência:

```bash
./gradlew :process:resolveAndLockAll :process-core:resolveAndLockAll --write-locks
./gradlew -Pruntime=container :process:resolveAndLockAll --write-locks
```
