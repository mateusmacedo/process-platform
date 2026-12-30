# Retorno: backend, #276 passo 1.6 (API, consumidor e rota do `access`)

**Nada foi compilado, testado nem formatado.** A única conferência foi estática: leitura das assinaturas e uma varredura de imports em 50 arquivos de `src/main`, sem pendência. Falta rodar `spotlessApply`, `testClasses` e os testes pelo Gradle.

## O que foi feito

### Núcleo (`assistance/core`)

- `ListOpenSuggestions` (novo): só as pendentes que a pessoa pode ler, com filtro opcional por processo.
- `ReadSuggestionParts`: não entrega partes de sugestão expirada nem cancelada.
- `ChangeSettings`: gravação com chave de idempotência e recibo (lib `idempotency`).
- `SettingsStore`: `receiptOf` e `save(settings, receipt)`, como métodos `default`.
- `PartTool` (novo): as ferramentas de parte por intenção, sobre as formas do contrato.
- `Suggestion.isReadableBy`, `SuggestionBase.hasProcess` público e três métodos do `ProposalContract` visíveis no pacote.

### Persistência (`assistance-persistence`)

- Item `RECEIPT#` da configuração, gravado na mesma transação, com TTL; `OpenWorkspaceWrites.put` aceita mais de um `Put`.

### API (`assistance/src/main`)

- Recursos REST de sugestões, configuração e mudanças, `ErrorMapper`, adaptadores do `access`, do `process` e da fila, `UseCases` e `application.properties`.
- `testAnswer` na leitura da sugestão. `HelloResource` e o `UseCases` antigo saíram com `trash`.

### Consumidor (`assistance/consumer/src/main`)

- Handlers `suggestions` e `inbox`; visibilidade de 60 s renovada a cada 20 s.
- `AccessMemberPermissions` com credencial de máquina e escopo `permissions.read`; `404 not_found` é espaço excluído e qualquer outra falha é sem resposta.
- Ferramentas de leitura e de parte, decorador da volta (span, causa reduzida, `SpendHeldAtMaximum`) e a linha única por sugestão.
- Medidas: `SuggestionStageMillis` (`queue`, `answer`), `SuggestionFirstPartMillis`, `ToolCalls`, `PartsRejected`, `SuggestionRetries`, `SuggestionRefusals`, `SpendHeldAtMaximum`.
- O esqueleto de stream (`adapters/in/stream`) saiu com `trash`.

### `access`

- `GET /workspaces/{id}/members/{personId}/permissions`: caso de uso `ListMemberPermissions`, recurso, resposta, `requirePermissionsScope` e o caminho em `tenant-paths`.

## Para o devops

- `assistance/core/build.gradle`: `api project(':idempotency')`. Sem isso o núcleo não compila.
- API e consumidor: `enforcedPlatform` do BOM `quarkus-amazon-services-bom`; `project(':assistance-persistence')`, `':rest-errors'` (API), `':outbox'`, `':tracing'`.
- API: `':process-document'`; `io.quarkus:quarkus-oidc`, `quarkus-rest-client-jackson`, `quarkus-hibernate-validator`, `quarkus-smallrye-openapi`.
- Consumidor: `':machine-client'`, `quarkus-oidc-client`, `quarkus-rest-client-oidc-filter`, `quarkus-rest-client-jackson`, `io.quarkiverse.amazonservices:quarkus-amazon-secretsmanager`. O consumidor importa `io.opentelemetry.api`, que o `':tracing'` traz.
- Os dois: `quarkus-amazon-dynamodb`, `quarkus-amazon-sqs`, `software.amazon.awssdk:netty-nio-client`.
- Testes: `testFixtures(':assistance-core')`, `testFixtures(':tracing')`, `rest-assured` no consumidor e `io.quarkus:quarkus-test-security-oidc` na API. Depois, locks e checksums.
- `serverless.yml`: funções `suggestions` e `inbox`, cada uma com `QUARKUS_LAMBDA_HANDLER`; função da fila com 150 s, lote 1 e concorrência máxima 5.
- Variáveis da API: `ASSISTANCE_OIDC_URL`, `ASSISTANCE_JWT_ISSUER`, `ASSISTANCE_JWT_CLIENT_ID`, `ASSISTANCE_ACCESS_URL`, `ASSISTANCE_PROCESS_URL`, `ASSISTANCE_TABLE_NAME`, `ASSISTANCE_SUGGESTIONS_QUEUE_URL`.
- Variáveis do consumidor: `ASSISTANCE_TABLE_NAME`, `ASSISTANCE_SUGGESTIONS_QUEUE_URL`, `ASSISTANCE_ACCESS_URL`, `ASSISTANCE_OAUTH_BASE_URL`, `ASSISTANCE_MACHINE_CLIENT_ID`, `ASSISTANCE_MACHINE_SECRET_ARN`.
- IAM da API: `GetItem`, `PutItem`, `UpdateItem`, `Query` e `ConditionCheckItem` na tabela e no `gsi1`; `sqs:SendMessage`.
- IAM do consumidor: o mesmo na tabela; `ReceiveMessage`, `DeleteMessage`, `GetQueueAttributes` e `ChangeMessageVisibility` nas duas filas; `secretsmanager:GetSecretValue`.
- Cliente de máquina com o escopo `permissions.read` e o id dele em `ACCESS_MACHINE_CLIENT_IDS`.
- `tools/ai/check-idempotency.mjs`: `assistance` falta em `SERVICES`.
- O OpenAPI do `access` e o do `assistance` precisam ser regenerados pelo build.

## Decisões (para o relatório da entrega)

| Questão                                      | Opções                                                            | Escolhida e porquê                                                                                |
| -------------------------------------------- | ----------------------------------------------------------------- | ------------------------------------------------------------------------------------------------- |
| Recibo da configuração                       | porta nova; métodos `default` em `SettingsStore`                  | `default`: os dublês dos testes continuam compilando                                              |
| Idempotência no núcleo                       | lib `idempotency`; tipos próprios                                 | lib, como o `access-core`                                                                         |
| `IdempotencyKey` próprio do núcleo           | remover; manter                                                   | manter: os testes o importam (o desenho previa remover)                                           |
| Escopo do recibo                             | por espaço; por espaço e pessoa                                   | `ws#pessoa`                                                                                       |
| Cancelar e parar                             | chave com recibo; chave sem recibo                                | sem recibo                                                                                        |
| `testAnswer`                                 | config `assistance.test-answers`; gravar o modelo na `Suggestion` | config: não muda o modelo guardado. A #277 precisa rever                                          |
| Campo `editing`                              | derivar; `null`                                                   | `null`: o corpo não traz o documento. O painel pode precisar                                      |
| Não membro na API                            | 403; 404                                                          | 404                                                                                               |
| Falha do `process`                           | código próprio; propagar (500)                                    | propagar: não há código definido                                                                  |
| `Stage` do cancelamento                      | estado gravado; `queued` ou `answering` por `attempts`            | pela contagem de tentativas                                                                       |
| Ferramentas                                  | beans; montadas por mensagem                                      | por mensagem (`Answering`), para o trace e a primeira parte                                       |
| Sem fornecedor                               | falhar `model_refused`; roteiro fixo                              | roteiro fixo por intenção (`TestConversations`): entendimento e uma pergunta, marcados como teste |
| Teto de uma volta determinística             | 0; 1000 micros                                                    | 1000, para a reserva de gasto ter efeito                                                          |
| Limites                                      | -                                                                 | 2 tentativas, 45 s por chamada, 70 voltas, 8 leituras, 60 partes, 3 recusas seguidas              |
| Visibilidade                                 | 6x o timeout (rule); 60 s renovados                               | 60 s, como manda o desenho: diverge da rule de `apps/backend`                                     |
| Administrador da plataforma sem participação | contar; não contar                                                | não contar (ver pendências)                                                                       |
| Escopo `permissions.read` no `access`        | propriedade; constante em método `default`                        | constante: `MockedDynamo` implementa `AccessConfig.Machine` por record                            |

## Pendências e riscos

- **Administrador da plataforma que não é membro:** a API o deixa pedir a sugestão (o grupo vem do token), e o consumidor a encerra com `permission_revoked`. Precisa de decisão: recusar já na API ou a rota do `access` considerar o grupo.
- Não há ferramenta para as partes `revision` e `example` (a tabela 2.3 do desenho não as lista).
- Disputas de escrita na configuração não ganharam medida nova.
- Não há teste novo meu para `PartTool`, `ObservedSuggestionTools` (medidas), `TestConversations`, `MessageVisibility` nem `ListOpenSuggestions`, além dos que o qa escreveu.
- Alerta e painel da pilha local (seção 6 do desenho) não são de `src/main` e ficam abertos.
- Um gancho do zsh recusou um comando meu com `--include` sem aspas; refiz com aspas, sem contorno.
