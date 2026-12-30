# Retorno do backend: vaga, marca do espaço e gasto (#276)

**Estado: escrito e conferido só por leitura. Nada foi compilado, formatado nem testado.**

## Feito

1. **Assinaturas** com comportamento: `Ports(..., openRequests)`, `CancelSuggestion(..., openRequests, clock)`, `AnswerSuggestion(..., tools, openRequests, closures, limits, clock)`, `OpenRequestStore.gaveUp` e o construtor de pacote de `DynamoOpenRequests` com `WriteDisputeLines`.
2. **Vaga**: tomada depois das recusas (gasto, revisão do rascunho, tamanho do contexto), devolvida se o `create` falhar, liberada depois de todo `conclude` de `AnswerSuggestion` (pronta, falha, cancelada, parada, vencida) e do cancelamento. A linha das cinco disputas sai na reserva e na liberação.
3. **Espaço aberto**: criação da sugestão e gravação da configuração em transação com o `ConditionCheck` da marca (`OpenWorkspaceWrites`); recusa com `workspace_deleted`.
4. **Consumidor**: confere `isClosed` antes de cada tentativa e encerra com `WORKSPACE_DELETED`, sem chamar o fornecedor.
5. **`committed` e `spent`** no item do mês; `MonthlySpend.committedMicros`.
6. **Removidos** `Spending.add`, e em `DynamoSpending` `add`, `sum`, `mark`, `isAlreadyCharged`, `reasonsOf`, as duas constantes deles e `SuggestionItems.CHARGED_ATTEMPTS`.

## Arquivos

Núcleo (`apps/backend/assistance/core/src/main/java/.../assistance/core`): `AssistanceError`, `application/service/{AnswerSuggestion,CancelSuggestion,RequestSuggestion,ReserveRequestSlot,ReleaseRequestSlot}`, `domain/model/MonthlySpend`, `domain/port/out/{OpenRequestStore,Spending}`.

Persistência (`packages/assistance-persistence/src/main/java/.../persistence`): `DynamoOpenRequests`, `DynamoSettings`, `DynamoSpending`, `DynamoSuggestions`, `SuggestionItems`, `Transactions` (`isRefusedAt`) e o novo `OpenWorkspaceWrites`.

Teste editado, só pela troca de nome: `core/src/testFixtures/.../InMemoryReservations.java` (`spentMicros()` para `committedMicros()`). `InMemoryAssistance.add` ficou como está.

## Decisões

| #   | Questão                                              | Opções                                                                                                                       | Escolhida                                        | Porquê                                                                                                                                                                                    |
| --- | ---------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------ | ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 1   | Onde fica a conferência da marca                     | a) classe `OpenWorkspaceWrites`, usada pelos dois adaptadores; b) repetir em cada um; c) método em `DynamoWorkspaceClosures` | a                                                | um lugar para a transação e a leitura da recusa                                                                                                                                           |
| 2   | Recusa das duas condições juntas                     | espaço excluído; item recusado                                                                                               | espaço excluído                                  | é o motivo definitivo                                                                                                                                                                     |
| 3   | Conflito na gravação da configuração                 | tentar de novo; falhar                                                                                                       | tentar de novo (`retryingConflicts`)             | a transação pode ser cancelada por disputa, e a sugestão já fazia assim                                                                                                                   |
| 4   | Onde conferir o espaço excluído no consumidor        | antes de cada tentativa; só uma vez na entrada; no portão de cada volta                                                      | antes de cada tentativa                          | cobre a retentativa; o portão por volta já tem `GateReason.WORKSPACE_DELETED` pela permissão                                                                                              |
| 5   | Liberar quando o `conclude` devolve `false`          | liberar; não liberar                                                                                                         | liberar                                          | repetir não muda nada, e `CloseWorkspaceSuggestions` não libera                                                                                                                           |
| 6   | Falha ao devolver a vaga depois de o `create` falhar | prevalece a da liberação; a original, com a outra em `suppressed`                                                            | a original                                       | não esconder a causa                                                                                                                                                                      |
| 7   | Falha ao liberar depois do desfecho gravado          | a) propagar; b) seguir e deixar a vaga para o prazo                                                                          | a                                                | o núcleo não tem log, e seguir esconderia a falha. **Vale rever**: em `AnswerSuggestion` perde o `SuggestionReport`, e no cancelamento o pedido responde erro com o cancelamento já feito |
| 8   | Texto de `workspaceDeleted()`                        | o do `run` (`run/core/RunError.java:80`, "O workspace foi excluído."); próprio                                               | próprio: "Este espaço de trabalho foi excluído." | o `assistance` diz "espaço de trabalho" nas outras mensagens                                                                                                                              |
| 9   | Atributo do custo no registro da chamada             | manter `settledMicros`; renomear                                                                                             | manter                                           | a decisão `committed`/`spent` é do item do mês                                                                                                                                            |
| 10  | Vaga quando a fila falha                             | devolver; manter                                                                                                             | manter                                           | a sugestão foi gravada, e a repetição a recupera                                                                                                                                          |

## Pendências e riscos

- Dois pedidos iguais simultâneos: se o `create` de um falhar, ele devolve a vaga que o outro também usa (mesmo id).
- O status HTTP de `workspace_deleted` é do entrypoint, que ainda não está no pedido.
- A role dos serviços precisará de `dynamodb:ConditionCheckItem` na tabela (não conferi o Terraform nem o `serverless.yml`).
- As transações de `create` e da configuração não gravam a linha de disputa; o pedido só a cita para a vaga.
- `MonthlySpend` não ganhou o gasto de verdade à parte (entrada 93): os testes fixam os dois campos; `spent` fica só na tabela.

## A rodar (quem orquestra)

1. `./gradlew :assistance-core:spotlessApply :assistance-persistence:spotlessApply` (há linha acima de 80 colunas em `DynamoSpending.hold`).
2. `:assistance-core:test` e `:assistance-persistence:test`.
