# integration

Serviço de integrações em Java 21 com Quarkus: webhooks de saída e entrada externa por integração ([ADR 0048](../../../docs/adr/0048-servico-de-integracoes-webhooks-e-entrada-externa.md)). Roda serverless, com HTTP acionado pelo API Gateway (HTTP API). O build é o Gradle multi-projeto da raiz do repositório, sempre pelo wrapper `./gradlew`.

## Estrutura

São três projetos Gradle, que viram três projetos do Nx:

- `integration-core` (`core/`): o domínio e os casos de uso em Java puro, sem Quarkus no classpath. O compilador barra qualquer import do runtime.
- `integration` (`src/`): a aplicação Quarkus da API. O recurso JAX-RS traduz a requisição e chama o caso de uso. `config/UseCases` liga os casos de uso às portas e aos adaptadores, e `config/IntegrationConfig` lê a configuração num único ponto.
- `integration-consumer` (`consumer/`): a aplicação Quarkus que consome o stream da tabela e as filas de entrada e de entregas (fan-out, envio assinado e varredura).

Os adaptadores de saída da API ficam em `adapters/out`: a consulta de permissões ao `access` em `rest`. O DynamoDB e o Secrets Manager ficam na lib `integration-persistence` (`packages/integration-persistence`), que a API e o consumidor usam.

Os logs saem em JSON no stdout, com o nível de `LOG_LEVEL`. O resultado do pedido de entrada, aceito ou com a carga recusada, fica nas recepções. O `requestId` dele segue na mensagem como correlação: é o `mdc.operationId` das linhas que ela causa depois, como a `Sinal externo difundido` e a `Mensagem do processo consumida` do `run-worker`. O pedido recusado leva o código em `mdc.code` da `request_completed` e conta na medida `RequestRefusals`, com `code`, `status` e `route`.

A aplicação HTTP usa a lib `tracing` ([ADR 0052](../../../docs/adr/0052-traces-http-com-opentelemetry-nos-servicos.md)): com `OTEL_EXPORTER_OTLP_ENDPOINT`, o pedido continua o trace de quem chamou e o repassa ao `access`, e o log leva `mdc.traceId` e `mdc.spanId`; `/health` fica sem span. A rota de eventos, chamada de fora, abre um trace novo, e o webhook de saída não leva o contexto de trace. As chamadas ao DynamoDB, ao Secrets Manager e ao Cognito entram no trace do pedido.

## Rotas e autenticação

Toda rota é do workspace e exige um token `Bearer` do Cognito. A permissão é `workspace:manage`, conferida a cada pedido pela consulta ao `access` com o token de quem chama. Inscrição de outro workspace responde `404`.

| Método   | Caminho                                                                                       | Sucesso                                                                                              | Cabeçalhos                                                       |
| -------- | --------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------- |
| `GET`    | `/v1/workspaces/{workspaceId}/webhooks`                                                       | `200`, com as inscrições sem segredo                                                                 | —                                                                |
| `POST`   | `/v1/workspaces/{workspaceId}/webhooks`                                                       | `201`, com `Location`, `ETag` e o `secret`                                                           | `Idempotency-Key`                                                |
| `PATCH`  | `/v1/workspaces/{workspaceId}/webhooks/{webhookId}`                                           | `200`, com a `ETag` nova                                                                             | `If-Match`, `Idempotency-Key`                                    |
| `DELETE` | `/v1/workspaces/{workspaceId}/webhooks/{webhookId}`                                           | `204`                                                                                                | `If-Match`, `Idempotency-Key`                                    |
| `GET`    | `/v1/workspaces/{workspaceId}/webhooks/{webhookId}/deliveries?cursor=`                        | `200`, página das mais novas                                                                         | —                                                                |
| `POST`   | `/v1/workspaces/{workspaceId}/webhooks/{webhookId}/deliveries/{deliveryId}/redeliveries`      | `202`, com a entrega reagendada                                                                      | `Idempotency-Key`                                                |
| `GET`    | `/v1/workspaces/{workspaceId}/inbound-integrations`                                           | `200`, com as integrações sem segredo                                                                | —                                                                |
| `POST`   | `/v1/workspaces/{workspaceId}/inbound-integrations`                                           | `201`, com `Location`, `ETag`, `clientSecret` e `tokenUrl` (só nesta resposta)                       | `Idempotency-Key`                                                |
| `PATCH`  | `/v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}`                           | `200`, com a `ETag` nova                                                                             | `If-Match`, `Idempotency-Key`                                    |
| `DELETE` | `/v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}`                           | `204`                                                                                                | `If-Match`, `Idempotency-Key`                                    |
| `GET`    | `/v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}/receptions?limit=&cursor=` | `200`, página das mais novas                                                                         | —                                                                |
| `POST`   | `/v1/workspaces/{workspaceId}/inbound-integrations/{integrationId}/events`                    | `202`, com o recibo (`messageId`, `receivedAt`) e `X-Request-Id`; a repetição devolve o mesmo recibo | `Idempotency-Key` (obrigatório) e token de máquina da integração |

- Alterar e excluir usam o `If-Match` com a revisão lida no `ETag`. Sem o cabeçalho, a resposta é `428`; com revisão velha, `412`.
- A integração de entrada aceita `CREATE_CARD` (com `target` de quadro e coluna), `SIGNAL_RUN`, `PUBLISH_SIGNAL` ou `PUBLISH_MESSAGE` (os três sem alvo). O `enabled` ausente na criação vale `true`. Cada workspace tem no máximo 20 integrações de entrada (`422`, `inbound_integration_limit_reached`). Quando o provedor de identidade não responde, criar e revogar devolvem `503` com `identity_provider_unavailable`; na revogação, a integração fica marcada e a repetição com a mesma chave termina a remoção.
- A rota de eventos é a entrada externa (ADR 0048, decisão 2): o sistema de fora chama `POST .../events` com o token de máquina da própria integração (Cognito, `client_credentials`, escopo `process-platform-services/integrations.ingest`). O tenant OIDC dessa rota é separado do padrão (que exige o client do BFF) e aceita só o escopo de ingestão. A checagem por pedido confere o `client_id` com a integração ativa do workspace e do id da rota; integração desligada, em remoção, revogada ou de outro workspace recebe 403, sem revelar se existe.
- `Idempotency-Key` é o id do remetente (de 1 a 63 caracteres visíveis, sem espaço) e é obrigatório (400 sem ele). A mesma chave com a mesma carga devolve o mesmo recibo, sem gravar nada, e deixa a linha de log `Evento externo repetido`, com o `eventId` do evento já gravado; com outra carga, 409. A janela de idempotência é de 7 dias: depois dela, a chave é aceita de novo.
- O corpo é JSON de até 64 KiB. `CREATE_CARD` aceita `title` (obrigatório, até 80 caracteres) e `description` (até 1000); `SIGNAL_RUN` aceita `runId` e `eventName`; `PUBLISH_SIGNAL` aceita `signalName` (obrigatório, até 500 caracteres) e `values` (opcional: objeto com texto, número, verdadeiro ou falso, nulo, objeto ou lista, em até cinco níveis de campos). `PUBLISH_MESSAGE` aceita `messageName` e `values`, nas mesmas formas. O sinal publicado vale para todas as execuções do workspace que o escutam naquele momento, e sem ninguém à escuta se perde. A mensagem publicada vai à única execução que a espera com as mesmas chaves de correlação; sem espera, fica guardada por até 30 dias, e com mais de uma, ninguém a recebe. O resultado fica no log e na medida `MessageDeliveries` do `run-worker`. Campo desconhecido ou de tipo errado recebe 422 com a lista `fields`, e a recusa aparece nas recepções como `REJECTED`.
- Limites conhecidos: o sinal com `data` é recusado (422); o sinal para uma execução inexistente é descartado pelo worker com `run_not_found` no log, sem DLQ; o token emitido segue válido até o `exp` depois da revogação, mas a rota o recusa por pedido (403); corpo acima de 64 KiB recebe a resposta de limite do Quarkus (413), sem o envelope de erro do serviço.
- Toda escrita usa `Idempotency-Key`. A repetição com o mesmo corpo devolve o resultado da primeira chamada, sem novo efeito. Com outro corpo, a resposta é `409 idempotency_key_reused`.
- A alteração troca a definição inteira (nome, URL, eventos e `enabled`), como as automações do quadro.
- O segredo de assinatura sai só na resposta da criação, no campo `secret`: `whsec_` seguido de 32 bytes em base64 padrão, como a especificação Standard Webhooks. Para trocar, exclua a inscrição e crie outra; não há rotação nesta versão.
- Os erros seguem o corpo comum `{"error":{"code","message","requestId"}}`, com `fields` quando um campo é recusado. Os códigos de negócio são `webhook_invalid` e `invalid_destination` (422, com `fields`), `webhook_limit_reached` (422, com o limite de 20 inscrições por workspace), `delivery_in_progress` e `webhook_removal_pending` (409).
- A URL do destino é `https`, e `http` só no stage local. A porta é vazia, 80 ou 443 (no stage local, qualquer porta, junto com o http), e a URL não leva credenciais nem passa de 2048 caracteres. A checagem do destino (porta, esquema, IP resolvido e faixas reservadas) é feita pelo consumidor na hora da entrega, antes de conectar.
- `GET /health` é público.
- O endereço e o id da API ficam no SSM em `integration/api/base-url` e `integration/api/id`.

## Prova do client em tempo de execução

`scripts/prove-runtime-client.sh [escopo]` prova, no Floci, o que a entrada externa depende só do Cognito (ADR 0048, decisão em aberto 2). Padrão: o escopo `process-platform-services/integrations.ingest`, criado em `infra/terraform/envs/local/platform/identity.tf`.

Prova:

- o escopo existe no servidor de recursos `process-platform-services`;
- um app client criado pela API durante a execução, com segredo e fluxo `client_credentials`, obtém token com `iss` do pool, `client_id` dele, `token_use=access`, o escopo e `exp` no futuro;
- dois clients criados na execução emitem tokens com `client_id` diferentes;
- depois de `delete-user-pool-client`, um pedido novo com as credenciais do client apagado é recusado (`400` no Floci), enquanto o outro client segue obtendo token;
- o token emitido antes do delete segue com `exp` no futuro e com a chave que o assinou presente no JWKS.

Não prova: a rota da entrada externa, a checagem por pedido do par `client_id` com a integração na tabela, nem a recusa de um client de outra integração. Esses passos são provados pelo `flociTest` da rota (`FlociInboundEventsTest`) e pelo smoke do serviço. A assinatura do token não é conferida pelo script; ela é do `quarkus-oidc` na rota.

O script cria e apaga só os clients que ele mesmo criou (nome com prefixo da execução), inclusive em falha. Sai com código diferente de zero se alguma verificação falhar. Segredos e tokens não aparecem na saída.

## Workspace excluído

O `integration-consumer` recebe `workspace.deleted.v1` ([ADR 0046](../../../docs/adr/0046-exclusao-de-workspace-e-evento-do-access.md)): grava a marca de encerramento, desliga as integrações de entrada e os webhooks do workspace e apaga a credencial de máquina de cada integração. Os itens e as entregas ficam guardados. O que já foi apagado leva `credentialErasedAt`, e a reentrega do evento continua de onde parou.

No intervalo até o evento, a entrada externa e o envio de webhook perguntam ao `access`, com a credencial de máquina do serviço, se o workspace ainda existe:

- Workspace excluído: a entrada responde `403`, com o texto das outras recusas, e a entrega fica em falha, com o resumo `espaco_excluido`.
- `access` sem resposta: a entrada responde `503`, e a entrega volta à fila sem gastar tentativa.

| Variável                           | Para quê                                                                                  |
| ---------------------------------- | ----------------------------------------------------------------------------------------- |
| `INTEGRATION_ACCESS_URL`           | Endereço do `access` (SSM `access/api/base-url`)                                          |
| `INTEGRATION_OAUTH_BASE_URL`       | Endereço do provedor que emite o token de máquina do serviço                              |
| `INTEGRATION_MACHINE_CLIENT_ID`    | Client do serviço (SSM `integration/cognito-client/id`)                                   |
| `INTEGRATION_MACHINE_SECRET_ARN`   | ARN do segredo do client no Secrets Manager (SSM `integration/cognito-client/secret-arn`) |
| `INTEGRATION_COGNITO_USER_POOL_ID` | Pool dos clients das integrações, onde o consumidor apaga a credencial                    |

## Persistência

A tabela é `integration/table/name`. Toda chave começa pelo workspace:

| Item                   | `pk`                             | `sk`                    |
| ---------------------- | -------------------------------- | ----------------------- |
| Inscrição              | `WS#<workspace>`                 | `SUB#<inscrição>`       |
| Contador do limite     | `WS#<workspace>`                 | `COUNT#webhooks`        |
| Entrega                | `WS#<workspace>#SUB#<inscrição>` | `DLV#<id>`              |
| Recibo de idempotência | `WS#<workspace>`                 | `RCPT#<pessoa>#<chave>` |

- O id da entrega começa pelo instante de criação em milissegundos, com largura fixa. A leitura decrescente lista as mais novas, e o reenvio acha a entrega pelo id, sem o instante.
- O `gsi1` é esparso: só a entrega com tentativa agendada leva `gsi1pk = DELIVERY` e `gsi1sk` com o instante, em UTC.
- O TTL (`expiresAt`) limpa os recibos em 24 horas e as entregas em 14 dias.
- A criação, a alteração, a exclusão e o reenvio gravam o recibo na mesma transação da mudança. A exclusão marca a inscrição, apaga o segredo e só então apaga a inscrição, com a vaga do limite. Se o segredo não sair, a inscrição fica marcada e a exclusão pode ser repetida com a mesma revisão.

O nome do segredo é `<prefixo><workspace>/<inscrição>`, com o prefixo em `integration/webhooks-secret-prefix/name` (`process-platform/<stage>/integration/webhooks/`).

## Adaptador de runtime

O runtime é escolhido no build, com `-Pruntime=`:

| Valor             | Artefato                            |
| ----------------- | ----------------------------------- |
| `lambda` (padrão) | `build/function.zip`                |
| `container`       | `build/quarkus-app/quarkus-run.jar` |

```bash
./gradlew :integration:quarkusBuild -Pruntime=container
```

O artefato de container roda no Floci, e não no host ([ADR 0050](../../../docs/adr/0050-ambiente-de-desenvolvimento-inteiro-no-floci.md)): com imagem, ele entra no env `infra-local-services` (registro em `infra/terraform/envs/local/services/services.auto.tfvars`) e sobe por `pnpm nx docker:run integration`.

## Contrato OpenAPI

`./gradlew :integration:quarkusBuild` regenera `openapi/openapi.yaml` e `openapi/openapi.json` a partir do código. O arquivo é versionado. O teste `GatewayRoutesParityTest` confere que cada operação do contrato tem um evento `httpApi` no `serverless.yml`, e que cada evento tem uma operação.

## Comandos

```bash
pnpm nx run-many -t test -p integration integration-core
pnpm nx run-many -t spotlessCheck -p integration integration-core
pnpm nx build integration     # zip JVM, para o Floci
pnpm nx deploy integration    # deploy no Floci
pnpm nx smoke integration        # smoke no Floci, com o receptor local (scripts/smoke-local.sh)
```

Os testes com cobertura e o teste contra o Floci rodam pelo Gradle:

```bash
./gradlew :integration:test :integration-core:test -Pcoverage
./gradlew :integration:jacocoTestCoverageVerification :integration-core:jacocoTestCoverageVerification -Pcoverage
./gradlew :integration:flociTest -Pruntime=container   # exige o Floci no ar
./gradlew :integration-consumer:flociTest        # entrega contra o Floci, com o receptor local
```

O `flociTest` usa a tabela e o prefixo que a camada de dados publica no SSM do stage local. O `flociTest` do consumidor usa as filas de entrada e de entregas do Floci: não rode com os mapeamentos de fila da função implantada ligados, porque ela consumiria as mensagens do teste. Ele cria uma inscrição num workspace de teste e a apaga no fim.

O `build` usa a configuration `floci` (JVM, `java21`) por padrão e o build nativo nos stages `dev`, `homolog` e `prod`.

## Dependências

Cada projeto tem o próprio lock (`gradle.lockfile`), e o modo container tem o `gradle-container.lockfile`. Depois de mudar uma dependência:

```bash
./gradlew :integration:resolveAndLockAll :integration-core:resolveAndLockAll --write-locks
./gradlew -Pruntime=container :integration:resolveAndLockAll :integration-core:resolveAndLockAll --write-locks
```
