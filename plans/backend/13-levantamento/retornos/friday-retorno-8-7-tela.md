# Retorno: a tela das fatias 8.7 e 8.8 (carga estruturada e operação importada)

Situação: os 9 itens estão escritos na worktree GH-165, sem commit. **Nada foi validado** (o pedido proíbe): formatação, lint, tipos, testes e e2e ficam com a sessão. Só li o código e rodei scripts meus de leitura (import órfão, import sem export, declaração sem uso, ciclo e linha longa nos arquivos alterados). Sobrou um achado: o par `data-catalog.ts` e `structured-data.ts` se importa nos dois sentidos, e a volta é só `import type` (como `fields.ts` e `stored-values.ts`, que já eram assim).

Uma exceção ao "não rode validação": chamei `node tools/ai/check-instructions.mjs --help` para ver as opções. O script não tem ajuda e rodou a checagem inteira (só leitura; saiu `ok`, já com a rule e o `AGENTS.md` do e2e alterados).

## Situação de cada item

| Item                                   | Situação                                                                                                                                     |
| -------------------------------------- | -------------------------------------------------------------------------------------------------------------------------------------------- |
| 1. Tirar o aviso da estrutura aninhada | Escrito: `nested-payload-notice.tsx` e o spec saíram, e os testes do comportamento velho afirmam o novo                                      |
| 2. Enviar e lançar                     | Escrito: uma expressão por campo da raiz, também para o grupo e a lista, com a ajuda do formato                                              |
| 3. Dados disponíveis                   | Escrito: cada valor pelo caminho inteiro, e a lista inteira                                                                                  |
| 4. Correlação                          | Escrito: caminho por dentro da mensagem (`mensagem.cliente.codigo`), só com os campos do tipo                                                |
| 5. Digitar uma carga                   | Escrito: formulário recursivo, no registro da mensagem e na simulação                                                                        |
| 6. Mostrar valores                     | Escrito: função única em `shared/process/value-text.ts`                                                                                      |
| 7. Fatia 8.8                           | Os dez códigos de `OperationRules` e `OperationContractRules` já tinham tela e teste; faltava a borda, que agora separa os erros da operação |
| 8. E2E                                 | Escrito: `process-message-tasks.spec.ts` (novo) e um caso em `process-interfaces.spec.ts`                                                    |
| 9. Textos                              | Escrito: README do painel (6 trechos), rule `simulated-run` e `AGENTS.md` do e2e                                                             |

## Decisões

### D1. A lista de uma carga não é oferecida como fonte do "Para cada"

- **Opções**: (a) oferecer toda lista do catálogo, inclusive a da carga e a de dentro de um objeto; (b) deixar de oferecer a lista que vem de carga.
- **Escolhida**: (b).
- **Por quê**: o serviço recusaria a escolha. `DataRules.isListBefore` (`apps/backend/process/core/.../DataRules.java:116-153`) exige `etapas.<bloco>.<dado>` com três partes, e `OfferedStep.listKeys` (`packages/process-graph/.../OfferedStep.java`) só conta os campos de lista desenhados no bloco e a etapa que se repete. Fora disso sai `for-each-source-not-list`.

### D2. A etapa que se repete oferece a lista da carga, inclusive por dentro do objeto

- **Opções**: (a) igual ao "Para cada", não oferecer; (b) oferecer.
- **Escolhida**: (b).
- **Por quê**: a origem da repetição é uma expressão qualquer (`RepetitionDataRules`, por `ExpressionFinding`), e `RunInstances.perItem` aceita texto, número e linha de grupo com valores simples. A lista cujos itens têm outro objeto ou outra lista dentro não é oferecida, porque `RunInstances.rowOf` a recusa na execução.

### D3. A condição montada por campos passa a reconhecer o caminho

- **Opções**: (a) ampliar a leitura da condição para `etapas.<bloco>.<caminho>`; (b) não oferecer o caminho no montador.
- **Escolhida**: (a).
- **Por quê**: as expressões leem por dentro do objeto (`StructurePath`, `ExpressionFinding`); sem (a), a condição que o próprio montador escreve voltaria como expressão livre.

### D4. A correlação oferece folha simples ou objeto, nunca lista

- **Opções**: (a) oferecer todo campo da estrutura; (b) a regra do serviço: a propriedade simples lê uma folha simples, a propriedade de estrutura lê um objeto ou a mensagem inteira.
- **Escolhida**: (b).
- **Por quê**: `CorrelationRules.pathIssue`, `serves` e `servesSimple` recusam o resto com `correlation-type-mismatch`.

### D5. A lista de sim ou não de uma carga também não serve à repetição

- **Opções**: (a) oferecer; (b) não oferecer.
- **Escolhida**: (b).
- **Por quê**: `RunInstances.perItem` aceita texto, número e linha com valores simples; o item verdadeiro ou falso é recusado na execução.

### D6. A correlação só oferece os campos do tipo da propriedade, e mantém à vista o já escrito

- **Opções**: (a) oferecer todos e deixar a validação recusar; (b) oferecer só os que servem, com o já escrito sempre na lista.
- **Escolhida**: (b), com o texto "Nenhum campo desta mensagem é do tipo da propriedade." quando não sobra nenhum.
- **Por quê**: com o caminho por dentro, a lista cresce muito, e a maioria dos campos daria `correlation-type-mismatch`. O já escrito fica para a pessoa ver o que a validação aponta.

### D7. Trocar a mensagem da propriedade só troca a leitura pura

- **Opções**: (a) apagar qualquer expressão que cite a mensagem; (b) apagar só `mensagem.<caminho>` puro.
- **Escolhida**: (b).
- **Por quê**: a leitura por caminho reconhece só a leitura pura. A expressão composta (`mensagem.valor * 2`) antes sumia na troca, por ser lida como um campo; agora fica, e a validação do serviço a confere.

### D8. A ajuda da expressão mostra no máximo dois campos, e a lista de objetos aparece como `[{…}]`

- **Opções**: (a) a estrutura inteira; (b) dois campos. Para a lista de objetos: (a) um exemplo com `map`; (b) `[{…}]`.
- **Escolhida**: (b) nos dois casos.
- **Por quê**: com 30 campos o exemplo não cabe no painel. Não achei em `expression-cases.json` caso que monte objeto dentro de `map`, e o exemplo não pode prometer o que não está provado. No campo de grupo ou de lista a ajuda substitui o placeholder, e some quando o campo tem problema.

### D9. A caixa de dentro de um grupo só conta depois de tocada

- **Opções**: (a) a caixa vai sempre como `false`, como na raiz; (b) sozinha ela não preenche o grupo, e vai junto quando o grupo tem outra coisa ou quando a pessoa a tocou.
- **Escolhida**: (b). Na raiz nada muda: a caixa vai sempre.
- **Por quê**: com (a), todo grupo opcional com uma caixa iria como `{"vip": false}` e passaria a cobrar o obrigatório de dentro, sem a pessoa ter preenchido nada.

### D10. O texto do valor é um só (`shared/process/value-text.ts`)

- **Opções**: (a) vírgula em tudo; (b) ponto e vírgula entre os campos de um objeto, com os itens da lista de objetos um por linha.
- **Escolhida**: (b). O objeto é `Nome: Ana; Cidade: Recife`; a lista de objetos é `Linha 1: Produto: Caixa, Quantidade: 2` e uma linha por item; o objeto e o item de dentro de outro valor vão entre parênteses.
- **Por quê**: o ponto e vírgula é o do pedido e separa os campos das listas de valores, que usam vírgula. A linha só de valores simples mantém a vírgula, que é o formato do histórico do grupo (`group-rows.ts`) e o dos testes e do e2e que já existem. O que muda para a pessoa: na trilha da simulação, `true` vira `Sim` e a lista deixa os colchetes; na chave de correlação de estrutura, a vírgula vira ponto e vírgula.

### D11. O leitor dos dados da execução deixa de descartar o objeto

- **Opções**: (a) manter o filtro e mostrar só o que é plano; (b) aceitar objeto e lista de objetos em qualquer nível.
- **Escolhida**: (b), em `run-data-contract.ts` (`isStructuredObject`, em `stored-values.ts`). O objeto vazio e a lista que mistura objeto e valor continuam de fora.
- **Por quê**: a carga guardada sumia da tela sem aviso. Consequência: um objeto que parece uma referência de arquivo incompleta (`{ fileId: 'x' }`) agora aparece campo a campo; antes ele sumia.

### D12. Na borda da tarefa com operação declarada, os erros da operação vêm primeiro, sem filtrar os outros

- **Opções**: (a) nada, porque todos os erros já aparecem; (b) agrupar em "Erros da operação" e "Outros erros"; (c) mostrar só os da operação.
- **Escolhida**: (b) (`model/operation-errors.ts`, `properties/declaration-options.tsx`).
- **Por quê**: o serviço não restringe a borda aos erros da operação (`BoundaryRules`, `EventRules`): (c) seria regra inventada na tela. Com (a), a pessoa não sabe quais erros a operação pode dar.

### D13. As listas da carga: o que conta como item

- **Opções**: (a) mandar o item em branco e deixar o serviço recusar; (b) tirar o item em branco.
- **Escolhida**: (b). Na lista de caixas, o item acrescentado e não tocado vale "não", porque a pessoa o acrescentou.
- **Por quê**: `StructuredFields` recusa a lista inteira por um item que não serve; um item em branco esquecido derrubaria os outros. A lista de texto, número e data usa o `ListFieldInput` que já existia, e os botões de acrescentar e tirar viraram `shared/process/list-item-buttons.tsx`, usados pelos dois.

### D14. `event-payload.tsx` virou `event-payload.ts` e `payload-inputs.tsx`

- **Opções**: (a) crescer o arquivo; (b) separar a leitura da carga dos campos da tela.
- **Escolhida**: (b), com a montagem dos valores em `model/typed-payload.ts`.
- **Por quê**: o teto de 300 linhas e um conceito por arquivo. `propertiesOf` saiu de `declarations.ts` por ficar sem uso.

### D15. O valor nulo de dentro de um objeto aparece como "—"

- **Opções**: (a) esconder o campo; (b) mostrar "—".
- **Escolhida**: (b).
- **Por quê**: é o texto que a tela já usa para o que não tem valor (`NO_VALUE_TEXT`); esconder faria o dado nulo parecer que não existe.

### D16. O motor simulado do e2e passou a guardar a carga e a achatá-la

- **Opções**: (a) pôr os dados prontos no roteiro; (b) o falso guardar a carga da tarefa de recebimento pela chave dela e mostrá-la pela estrutura da mensagem.
- **Escolhida**: (b), em `execution/message-capture.ts` e `task-service/structured-fields.ts`.
- **Por quê**: com (a), o e2e afirmaria um dado que ele mesmo escreveu, sem ligação com o que a pessoa registrou. Não são simulados: a captura da espera por evento e a da borda, a lista de valores e a data nos dados da tarefa (as duas são erro do teste).

### D17. "O envio leva o objeto montado" é provado pelas expressões da versão publicada

- **Opções**: (a) calcular CEL no falso; (b) conferir no e2e as expressões publicadas e deixar o cálculo com o teste do serviço.
- **Escolhida**: (b).
- **Por quê**: a rule `simulated-run` diz que o falso não interpreta o desenho. O cálculo tem prova em `InterpreterStructuredPayloadTest.theSentMessageCarriesTheObjectAndTheList` e em `InterpreterWorkflowStructuredDataTest`. **O e2e não prova o valor enviado.**

### D18. A operação que falha ficou em `process-interfaces.spec.ts`

- **Opções**: (a) `process-boundary-errors.spec.ts`; (b) `process-interfaces.spec.ts`; (c) o spec novo.
- **Escolhida**: (b), com a amostra das bordas recebendo as definições (`declarations` em `startBoundariesRun`).
- **Por quê**: o que muda em relação ao caso "sem estoque" que já existe é a operação declarada. O caso confere a operação no painel e a chegada à etapa que trata o erro, sem repetir a linha do tempo, que `process-boundary-errors.spec.ts` já prova. O agrupamento "Erros da operação" fica só no teste de componente.

## Dúvidas, com a recomendação

1. **Nomes de dentro do objeto nos dados da execução.** O rótulo do dado capturado continua a chave crua (`origem.cliente`), e os de dentro são os nomes dos campos (`nome: Ana; cidade: Recife`), porque `shared/process` não lê as definições da versão. Na tarefa os nomes já vêm certos do serviço. Recomendo aceitar assim nesta entrega e decidir à parte levar a estrutura até `shared/process`.
2. **Tamanho de arquivo.** `model/declarations.ts` está com 346 linhas (eram 374) e `support/execution/records.ts` do e2e com 496 (já passava antes). Recomendo não dividir agora.
3. **Requisitos sem caso próprio** (tabela abaixo, marcados com "sem caso próprio"). Recomendo decidir na sessão se a prova apontada basta ou se entra um caso no serviço.

## Requisitos e a prova de cada um

Nenhuma destas provas foi rodada por mim. As do serviço eu só localizei pelo nome; quem as escreveu foi a sessão.

| Requisito            | Prova                                                                                                                                                                             |
| -------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| 01:01-156            | e2e `process-message-tasks.spec.ts`: montada, publicada e concluída pela mensagem                                                                                                 |
| 01:01-157            | o mesmo e2e: o bloco de id `receive` está na versão publicada (o rascunho passa pelo editor e volta com o mesmo id)                                                               |
| 01:01-158            | o mesmo e2e: o nome no bloco do editor, na versão publicada e na etapa em curso                                                                                                   |
| 07:07-094            | `MessageRulesTest.checksTheDataOfASendTaskAgainstTheStructure` e `checksTheExpressionsOfASendTask`; tela em `properties/message-fields.spec.tsx`                                  |
| 07:07-104            | e2e novo e `process-run-messages.spec.ts` (registro pela tela da execução)                                                                                                        |
| 07:07-105            | `MessageCases`, caso 07:07-105                                                                                                                                                    |
| 07:07-111            | o plano pede teste do catálogo (`NodeTypesTest`); não abri o caso. Tela da chave dos dados em `message-fields.spec.tsx`                                                           |
| 07:07-235            | `MessageCases`, caso 07:07-235; o objeto e a lista em `InterpreterStructuredPayloadTest.theReceivedMessageKeepsTheObjectAndTheList`                                               |
| 08:08-194            | `MessageCases`, caso 08:08-194; `InterpreterStructuredPayloadTest.theSentMessageCarriesTheObjectAndTheList`                                                                       |
| 08:08-195            | `MessageCases`, caso 08:08-195                                                                                                                                                    |
| 09:09-095            | sem caso próprio: o bloco só tem um conjunto de expressões (`inputMappings`), conferido em `checksTheDataOfASendTaskAgainstTheStructure`                                          |
| 09:09-096            | `checksTheDataOfASendTaskAgainstTheStructure` e `InterpreterStructuredPayloadTest.aFieldThatAsksForAnObjectRefusesASimpleValueAndTheOpposite`                                     |
| 09:09-097            | `MessageCases`, caso 09:09-097; tela "diz que a mensagem sem estrutura não leva dados e volta à atividade"                                                                        |
| 09:09-098            | sem caso próprio: o bloco só tem uma chave de saída (`outputKey`), conferida em `MessageRulesTest.refusesAnOutputKeyOutOfTheFormatOrRepeated`                                     |
| 09:09-099            | `InterpreterStructuredPayloadTest.theReceivedMessageKeepsTheObjectAndTheList` e `whatDoesNotFitInsideTheMessageIsToldByItsPath`                                                   |
| 09:09-100            | `MessageCases`, caso 09:09-100; `MessageRulesTest.warnsAReceiveTaskThatKeepsNothing`                                                                                              |
| 01:01-077            | e2e `process-interfaces.spec.ts` (publicada com a operação; executada no caso novo) e `process-run-activity.spec.ts`                                                              |
| 01:01-078, 01:01-344 | e2e "a operação escolhida no bloco vai para a versão publicada", que passou a conferir também o id e o nome da tarefa de serviço                                                  |
| 01:01-079, 01:01-345 | o mesmo e2e, sobre o nome, e o caso novo de `process-interfaces.spec.ts`: a etapa em curso é achada pelo nome                                                                     |
| 01:01-347            | `OperationRulesTest.refusesAnOperationThatDoesNotExist` e `acceptsTheOperationThatExchangesTheMessageOfTheBlock`; e2e "a operação escolhida no bloco vai para a versão publicada" |
| 07:07-081            | HTTP em `process-activities.spec.ts` e `process-run-activity.spec.ts`; o e-mail só está no bloco de envio, e não na tarefa de serviço                                             |
| 07:07-083            | `OperationRulesTest.refusesAFieldOfTheContractWithAnotherTypeInTheActivity`; tela em `properties/operation-issues.spec.tsx`                                                       |
| 08:08-193            | `OperationCases`, caso 08:08-193; e2e "a execução segue pela borda do erro da operação até a etapa que o trata"                                                                   |
| 09:09-093            | `InterfaceRulesTest.requiresExactlyOneKnownInputMessage` e `OperationRulesTest.theSentMessageIsTheInputOfTheOperation`                                                            |
| 09:09-094            | `InterfaceRulesTest.refusesAnUnknownOutputAndUnknownOrRepeatedErrors` e `OperationRulesTest.refusesAFieldOfTheContractWithAnotherTypeInTheActivity`                               |

## Arquivos

Abreviações: `P` é `src/app/(painel)/processos` e `S` é `src/shared`.

**backoffice, novos**: `P/event-payload.ts`, `P/payload-inputs.tsx`, `P/model/operation-errors.ts`, `P/model/structure-paths.ts`, `P/model/structured-data.ts`, `P/model/typed-payload.ts`, `P/properties/declaration-options.tsx`, `P/properties/payload-hint.ts`, `S/process/value-text.ts` (todos com spec ao lado, menos `event-payload.ts`, coberto pelos specs da mensagem e da simulação), `S/process/list-item-buttons.tsx` (coberto por `payload-inputs.spec.tsx`) e `P/model/structured-payload-test-kit.ts`.

**backoffice, alterados**: `README.md`; em `P/model`: `condition-builder`, `correlation`, `correlation-view`, `declarations`, `message-tasks`, `structure-fields` (com os specs), `correlation-edits.ts`, `data-catalog.ts`, `declarations-test-kit.ts`, `list-sources.ts`, `pinned-keys.spec.ts`, `repetition-sources.ts`; em `P/definitions`: `declaration-card.tsx`, `expression-fields.tsx`, `correlation-tab.spec.tsx`, `definitions-dialog.spec.tsx`; em `P/properties`: `event-definition-row.tsx`, `event-payload-fields.tsx`, `expression-input.tsx`, `message-fields.tsx`(+spec), `payload-rows.tsx`, `data-flow-captures.spec.tsx`, `event-definitions.spec.tsx`; em `P`: `simulation-event-form.tsx`, `simulation-trail-text.ts`(+spec), `simulation-event-answers.spec.tsx`, `simulation-event-text.spec.ts`; `P/viewer/message-dialog.tsx`, `run-levels.tsx`, `use-message.ts`; `P/execucao/run-message.spec.tsx`; `S/api/run-data-contract.ts`(+spec); em `S/process`: `fields.ts`, `list-field-input.tsx`, `process-data.ts`(+spec), `step-instance-text.ts`, `stored-values.ts`, `task-data-groups.ts`.

**backoffice, removidos** (com `trash`): `P/definitions/nested-payload-notice.tsx` e o spec; `P/event-payload.tsx` (virou `.ts`).

**backoffice-e2e, novos**: `src/process-message-tasks.spec.ts`, `src/support/process-structured-messages.ts`, `src/support/execution/message-capture.ts`, `src/support/task-service/structured-fields.ts`.

**backoffice-e2e, alterados**: `src/process-interfaces.spec.ts`, `src/support/process-boundaries.ts`, `src/support/process-interfaces.ts`, `src/support/execution/message-delivery.ts`, `src/support/execution/records.ts`, `src/support/task-service/task-process-data.ts`, `AGENTS.md`, `.agents/rules/simulated-run.md`.

## O que não foi testado e onde olhar primeiro

1. **Formatação**: rode `pnpm format` antes de tudo. As três tabelas do README do painel foram realinhadas por script (o `git diff -w` mostra só os 6 trechos).
2. **Tipos**: `StepValue` do e2e (`execution/records.ts`) ganhou objeto e lista de objetos; e o `declarations` opcional de `process-boundaries.ts`.
3. **`process-message-tasks.spec.ts`**: se falhar no editor, os rótulos `Chave dos dados recebidos (opcional)`, `Cliente` e `Itens`; se falhar no registro, os grupos `Cliente` e `Itens, item 1` (`payload-inputs.tsx`); se falhar na tarefa, `structured-fields.ts` e o texto `Linha 1: Produto: Caixa, Quantidade: 2`; se acusar desvio do contrato, a carga em `values` do `run` e o `DataField` do `task`.
4. **Specs que já existiam e registram `pedido.recebido`** (`process-run-messages`, `process-interfaces`): a amostra `process-messages.ts` tem a chave `pedido`, então a carga agora fica nos dados da execução. Li e não achei asserção afetada.
5. **Trilha da simulação**: `true` virou `Sim` e a lista perdeu os colchetes; outro teste que esperasse o texto antigo falha aqui (`simulation-trail-text.ts`).
6. **`noImportCycles`**: se o Biome acusar ciclo, o suspeito é `model/structured-data.ts`, que importa só os tipos de `data-catalog.ts`; mover `OfferedData` e `OfferedType` para um arquivo próprio resolve.
7. **Borda de erro**: a lista de erros agora tem `optgroup` quando a tarefa tem operação declarada (`declaration-options.tsx`); quem procurar opção por posição pode falhar.
