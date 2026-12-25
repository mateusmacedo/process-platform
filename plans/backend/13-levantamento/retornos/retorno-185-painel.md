# F7 (issue #185), painel e e2e da Interface e da Operation: retorno

Situação: PARCIAL

Abreviações: `BO` = `apps/frontend/backoffice/src`, `P` = `BO/app/(painel)/processos`, `E2E` = `apps/frontend/backoffice-e2e/src`.

## Andamento por item do pedido

| Item                                   | Código  | Teste |
| -------------------------------------- | ------- | ----- |
| 9a. Divisão de `draft-declarations.ts` | escrito | passa |
| Demais                                 | a fazer | -     |

## Divisão de `P/model/draft-declarations.ts` (para a outra sessão)

As funções foram movidas com o mesmo corpo; só mudou o arquivo em que moram e o `export` das que passaram a ser lidas de fora. Sem arquivo que só reexporta: quem importa aponta para a origem.

| Arquivo novo                         | O que mora nele                                                                                                                       | Aba                                |
| ------------------------------------ | ------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------- |
| `P/model/draft-items.ts`             | `readItem`, a leitura da estrutura (`readStructure`, `readProperties`, `readProperty`) e as guardas delas                             | Itens de dados                     |
| `P/model/draft-messages.ts`          | `readMessage`                                                                                                                         | Mensagens                          |
| `P/model/draft-signals.ts`           | `readSignal`                                                                                                                          | Sinais                             |
| `P/model/draft-errors.ts`            | `readError`                                                                                                                           | Erros                              |
| `P/model/draft-escalations.ts`       | `readEscalation`                                                                                                                      | Escalações                         |
| `P/model/draft-correlation.ts`       | `readCorrelationProperty`, `readCorrelationKey`, `readCorrelationSubscription`                                                        | Correlação                         |
| `P/model/draft-event-definitions.ts` | `readDefinition` e os campos de evento do bloco (`readEventDefinitions`, `readDefinitionRefs`, `readEventInputs`, `readEventOutputs`) | definições reutilizáveis e o bloco |
| `P/model/draft-named-declaration.ts` | `readDeclared`, comum a erro, escalação, sinal e mensagem                                                                             | comum                              |
| `P/model/draft-members.ts`           | `Tally`, `readList`, `optional`, `isText`, `isFlag`, `compact`, `readBase`                                                            | comum                              |

- `P/model/draft-declarations.ts` fica só com `readDeclarations`, que junta as leituras.
- A colaboração já tinha o arquivo dela, `P/model/collaboration-reading.ts`: só o import mudou.
- Quem muda a estrutura do item mexe em `P/model/draft-items.ts` e em mais nenhum destes.
- Testes: `P/model/draft-event-definitions.spec.ts` (novo) recebeu os dois casos dos campos de evento; o resto ficou em `P/model/draft-declarations.spec.ts`, sem mudança de caso.
