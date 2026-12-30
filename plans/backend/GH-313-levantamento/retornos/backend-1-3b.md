# Retorno do backend: gravação que respeita o encerramento do espaço (#322)

**Nada compilado nem testado** (Gradle é de quem orquestra). Sem commit. Conferido só por leitura do código.

## Como ficou

- A transação de criar e alterar leva um `ConditionCheck` sobre a marca (`attribute_not_exists(pk)`), como **último item**, para não mudar os índices do recibo e da outbox que os testes usam.
- `integration`: a chave é a de `DynamoWorkspaceClosures.key` (`pk=WS#<ws>`, `sk=CLOSED`). Cobre `add` e `change` de integração de entrada e de webhook (religar é `change`). `add` e `change` já eram transações.
- `board`: a chave é a da marca do board (`pk=WS#<ws>#CLOSED`, `sk=CLOSED`, `packages/board-persistence/.../DynamoWorkspaceClosures.java`). Cobre `create` e `save` de automação.
- O encerramento não leva a condição: no `integration` ele usa `disable` e `markCredentialErased` (fora da transação guardada); no `board`, o método novo `Automations.saveForShutdown`.
- Leitura consistente depois da marca: `listIn` das integrações e dos webhooks ganhou `consistentRead(true)`; `Automations.of` já tinha.

### Tradução da transação cancelada (pelo motivo de cada item)

| Motivo                                    | `integration` (`IntegrationWrites.transactWhileOpen`)                        | `board` (`CommandRecords.commitWhileOpen`)                                               |
| ----------------------------------------- | ---------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| `ConditionalCheckFailed` no item da marca | `IntegrationError.workspaceDeletedOnWrite()`, antes de qualquer outra recusa | `BoardError.workspaceDeleted()`; recibo recusado (repetição) e disputa vêm antes         |
| `ConditionalCheckFailed` nos demais itens | o erro de antes, pela posição                                                | o de antes                                                                               |
| `TransactionConflict`                     | qualquer item: repete a transação até 3 vezes, com backoff de 50 a 400 ms    | no item da marca: repete igual; nos demais: como antes (`preconditionFailed` de disputa) |

A resposta é `403`, código `forbidden`, com o texto de falta de permissão: é o que quem administra já recebe de um espaço excluído. O código interno é `WORKSPACE_DELETED`.

### Observabilidade

- Recusa: linha `Write refused: workspace deleted effect=… workspaceId=…` e medida `DeletedWorkspaceRefusals` (`effect`: `inbound_integration`, `webhook`, `automation`), em `adapters/in/rest/RefusedWrites` de cada API.
- Falha ao apagar o client da criação: porta nova `OrphanedMachineClients`, adaptador `LoggedOrphanedClients`, linha em nível de erro `Machine client left without an integration workspaceId=… clientId=…`, sem o segredo.

## Arquivos (`src/main`)

- `packages/integration-persistence`: `IntegrationWrites`, `DynamoRefusals`, `DynamoInboundIntegrations`, `DynamoWebhookSubscriptions`, `DynamoWorkspaceClosures` (`key` visível no pacote).
- `integration/core`: `IntegrationError`, `CreateInboundIntegration`, `domain/port/out/OrphanedMachineClients` (novo).
- `integration` (API): `adapters/out/identity/LoggedOrphanedClients` e `adapters/in/rest/RefusedWrites` (novos), `InboundIntegrationsResource`, `WebhooksResource`, `config/UseCases`.
- `packages/board-persistence`: `CommandRecords`, `DynamoAutomations`, `DynamoWorkspaceClosures` (`key` visível no pacote).
- `board/core`: `BoardError`, `domain/port/out/Automations`, `ShutDownBoardWorkspace`.
- `board` (API): `adapters/in/rest/RefusedWrites` (novo), `AutomationsResource`, `ErrorMapper`.

## Devops

**Nada a mudar**: `integration/serverless.yml:89` e `board/serverless.yml:91` já concedem `dynamodb:ConditionCheckItem`, e as criações e alterações só acontecem nas APIs.

## Decisões

| Questão                                    | Opções                                                             | Escolhida e porquê                                                                                              | Fonte                                                  |
| ------------------------------------------ | ------------------------------------------------------------------ | --------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------ |
| Posição do item da marca                   | primeiro; último                                                   | último: os testes atuais seguem com os mesmos índices                                                           | `DynamoAutomationsTest`                                |
| Encerramento sem a condição no `board`     | condição só com `enabled=true`; decidir pelo autor; método próprio | método próprio com `default` que chama `save`: explícito, e criar ou alterar desligada também é recusado        | pedido                                                 |
| Disputa no item da marca                   | deixar como estava; repetir                                        | repetir: a conferência faz gravações do mesmo espaço disputarem um item, e a transação cancelada não grava nada | `CommandRecords.settle`, `TransactionActions.disputed` |
| Erro da gravação recusada no `integration` | o `workspaceDeleted()` atual; fábrica nova com o mesmo código      | fábrica nova: o texto do atual fala em "mensagens"                                                              | `IntegrationError`                                     |
| Registro do client órfão                   | `System.Logger` no núcleo; logar no adaptador do Cognito; porta    | porta: o núcleo não tem logger, e o adaptador do Cognito não sabe se a falha será repetida                      | `integration/core/build.gradle`                        |
| Onde registrar a recusa                    | `ErrorMapper`; recurso                                             | recurso: a entrada externa já registra a dela, e no mapper sairia duas vezes                                    | `InboundEventsResource`                                |

## Resíduo que fica

`Boards.list` usa índice secundário (`DynamoBoards.firstPage`, `BY_NAME_INDEX`), que não aceita leitura consistente, e não há partição da tabela que liste os quadros do espaço. Um quadro criado instantes antes da marca pode escapar do encerramento, com as automações dele ligadas. A agenda confere a marca antes de rodar, então não há efeito; não há credencial envolvida. Fechar isso pede um item novo de listagem na tabela.

## Testes que faltam (qa-322)

Compilação dos atuais: nenhuma assinatura mudou (só acréscimos). As fakes `InMemory*` não recusam gravação depois da marca.

1. `DynamoInboundIntegrationsTest` e `DynamoWebhookSubscriptionsTest`: `add` e `change` levam o `ConditionCheck` da marca por último; recusa nele vira `WORKSPACE_DELETED` (mesmo com outra condição recusada); `TransactionConflict` é repetido; `listIn` pede leitura consistente.
2. `DynamoAutomationsTest`: o mesmo para `create` e `save`; `saveForShutdown` sem a condição; repetição do mesmo pedido com a marca presente devolve o resultado do recibo.
3. Gravação antes da marca com o encerramento em seguida: o item é encontrado e desligado (e o client apagado).
4. `CreateInboundIntegration`: gravação recusada apaga o client; apagamento que falha chama `OrphanedMachineClients.left` com o id e devolve o erro original.
5. API: a recusa responde `403 forbidden` e emite `DeletedWorkspaceRefusals`; `LoggedOrphanedClients` registra em erro, sem segredo.
6. `ShutDownBoardWorkspace`: usa `saveForShutdown` (um mock Mockito de `Automations` não executa o `default`).

Pela ordem vermelho e verde das regras comuns, o código já está escrito: a falha esperada desses testes só aparece contra o código anterior.

## Gradle

```bash
./gradlew --no-daemon :integration-core:spotlessApply :integration-persistence:spotlessApply :integration:spotlessApply :board-core:spotlessApply :board-persistence:spotlessApply :board:spotlessApply
./gradlew --no-daemon :integration-core:test
./gradlew --no-daemon :integration-persistence:test
./gradlew --no-daemon :integration:test
./gradlew --no-daemon :integration-consumer:test
./gradlew --no-daemon :board-core:test
./gradlew --no-daemon :board-persistence:test
./gradlew --no-daemon :board:test
./gradlew --no-daemon :board-consumer:test
```

## Não conferido

- Compilação, partida das aplicações (injeção de `OrphanedMachineClients`) e testes.
- O `ConditionCheck` e os motivos de cancelamento contra o Floci.
- O ADR 0046 (decisão 36: a gravação confere a marca) é de documentação e não foi editado.
