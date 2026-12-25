# F7 (issue #185), painel e e2e da Interface e da Operation: retorno

Situação: FINAL

Abreviações: `BO` = `apps/frontend/backoffice/src`, `P` = `BO/app/(painel)/processos`, `E2E` = `apps/frontend/backoffice-e2e/src`.

## Resumo

A pessoa declara as interfaces de serviço e as operações na aba "Serviços" das Definições, escolhe a operação no bloco e na definição de mensagem e vê, no diagrama da execução, qual operação vale na versão e se ela foi escolhida. O documento guarda `interfaces`, `supportedInterfaceRefs` e os `operationRef` sem perda.

## Conferido antes de escrever

- **O documento**: `interfaces: [{id, name, documentation, operations: [{id, name, documentation, inMessageRef, outMessageRef, errorRefs}]}]`, `supportedInterfaceRefs` e os `operationRef` da tarefa automatizada, do envio, do recebimento e da definição de mensagem (`plans/backend/13-levantamento/retornos/retorno-185-nucleo.md`, "Contratos para o painel e para a F8").
- **A leitura da versão**: `operations: [{path, nodeId, definitionId, interfaceRef, operationRef, chosen}]`, sem membro obrigatório (`apps/backend/process/openapi/openapi.yaml:1626` e `:1046`). O bloco com `operationRef` que não existe não entra na lista (`OperationInUse.java`).
- **O catálogo de atividades**: `GET /activity-types` passa a ter `interfaces`, ao lado de `items` (`apps/backend/process/openapi/openapi.yaml:16` e `:1238`).
- **O dono de cada problema** (`InterfaceRules.java`): o de nome, de id e de falta de operações, na interface; os da operação, nela; a oferta que não existe, no próprio id dela; a oferta repetida, sem dono (`InterfaceRules.java:137`).
- **A comparação de revisões**: o serviço já devolve o nome e o tipo de cada diferença, "Interface" (`RevisionDiff.java:264`) e "Interfaces oferecidas" (`DeclarationChange.java:14`). A tela mostra o que vem, e o código dela não mudou; entrou o teste.

## Andamento por item do pedido

| Item                                   | Código  | Teste                                                                                                                                   |
| -------------------------------------- | ------- | --------------------------------------------------------------------------------------------------------------------------------------- |
| 1. Não perder dado (ida e volta)       | escrito | passa                                                                                                                                   |
| 2. Aba "Serviços" das Definições       | escrito | passa                                                                                                                                   |
| 3. Operação no bloco e na mensagem     | escrito | passa                                                                                                                                   |
| 4. Envio com operação declarada        | escrito | passa                                                                                                                                   |
| 5. Trocar o id de uma mensagem         | parcial | a troca da mensagem escolhida leva a operação, e passa; a troca do **id** não existe em nenhuma tela, e nada foi escrito para ela (D13) |
| 6. Validação e comparação de revisões  | escrito | passa                                                                                                                                   |
| 7. Versão publicada e execução         | escrito | passa                                                                                                                                   |
| 8. E2E                                 | escrito | não rodado (pedido); falsos conferidos contra o OpenAPI                                                                                 |
| 9a. Divisão de `draft-declarations.ts` | escrito | passa                                                                                                                                   |
| 9b. `pinKeys` das propriedades         | escrito | passa; o teste novo falhava com o código anterior                                                                                       |
| 9c. `openBlock` copiado                | escrito | não rodado (e2e)                                                                                                                        |

## Decisões

### D1. `interfaces` e `supportedInterfaceRefs` obrigatórios em `Declarations`

- **Opções**: membros opcionais, lidos com `?? []` em cada uso; obrigatórios, com a lista vazia em `EMPTY_DECLARATIONS`.
- **Escolhida**: obrigatórios (`P/model/declarations.ts:178` a `:181` e `:194`), gravados só com conteúdo (`P/model/draft.ts:116`).
- **Por quê**: é o que `correlationKeys` e as outras listas já fazem; opcional espalharia a guarda por toda consulta.
- **Fonte**: `P/model/declarations.ts`, seção `Declarations`; `retorno-185-nucleo.md`, "Documento".

### D2. De onde a tela tira as operações do catálogo

- **Opções**: ler `interfaces` da resposta de `GET /activity-types`; derivar de `items`, que a tela já lê, com o título e a versão.
- **Escolhida**: derivar de `items` (`P/activity-switch.ts:44`, `P/model/offered-operations.ts:47`), com o nome das duas interfaces embutidas em constante (`P/model/operation-refs.ts:10`), igual ao de `EmbeddedInterface.java`.
- **Por quê**: cada operação embutida é uma versão de atividade, e a tela já mostra a atividade como "Título (versão N)"; ler as duas listas daria dois nomes para a mesma coisa. O falso do e2e responde `interfaces` assim mesmo, como o serviço.

### D3. Operação do catálogo no envio com mensagem escolhida

- **Opções**: manter o `messageRef` e deixar a validação apontar; tirar o `messageRef`.
- **Escolhida**: tirar (`P/model/operation-choice.ts:91`).
- **Por quê**: o `process` recusa as duas juntas (`operation-message-mismatch`, terceiro texto), e a escolha da pessoa diz qual das duas vale.

### D4. O que a operação declarada faz com a mensagem do bloco

- **Opções**: não mexer na mensagem; trazer sempre a mensagem de entrada; trazer só quando não há dúvida.
- **Escolhida**: no envio, a de entrada; no recebimento e na captura, a de entrada só quando a operação não responde (`P/model/operation-choice.ts:63` e `:110`).
- **Por quê**: quem envia só pode levar a de entrada. Quem recebe pode esperar a de entrada ou a de resposta: com as duas possíveis, a escolha da pessoa fica, e a validação aponta se não for nenhuma delas.

### D5. Trocar a mensagem do envio que tem operação declarada

- **Opções**: limpar a atividade, a conexão e a entrada, como no envio pela plataforma; só trocar a mensagem.
- **Escolhida**: só trocar (`P/model/message-tasks.ts:69`). Ao voltar para a operação da plataforma, a atividade e a conexão saem, e das expressões ficam as dos campos que a mensagem tem.
- **Por quê**: com a operação declarada, `inputMappings` é a entrada da atividade; na da plataforma, é a carga da mensagem. A troca de sentido só acontece quando a operação muda.

### D6. `sentByPlatform` ao lado de `sendsMessage`

- **Opções**: mudar o sentido de `sendsMessage`; criar uma pergunta nova.
- **Escolhida**: a nova (`P/model/message-tasks.ts:20`), usada em `P/properties/block-fields.tsx:108`, `P/properties/message-fields.tsx:260` e `P/model/data-catalog.ts:182`; `sendsMessage` ficou igual.
- **Por quê**: "o bloco leva uma mensagem" e "é a plataforma que a envia" deixaram de ser a mesma coisa, e quem lê a mensagem do bloco (critério de correlação, símbolo) continua precisando da primeira.

### D7. O que a plataforma oferece

- **Opções**: uma operação por mensagem do processo; só a da mensagem já escolhida.
- **Escolhida**: só a da mensagem escolhida (`P/model/offered-operations.ts:47`).
- **Por quê**: a operação `platform.message.<id>.v1` de outra mensagem seria sempre `operation-message-mismatch`; para trocar de mensagem existe o campo "Mensagem".

### D8. Rótulo "Operação do serviço"

- **Opções**: "Operação"; "Operação do serviço".
- **Escolhida**: a segunda (`P/model/conversion.ts`, `FIELD_LABEL.operationRef`); na definição de mensagem de um evento, "Operação do serviço da mensagem N" (`P/properties/definition-operation.tsx:53`).
- **Por quê**: "Operação" já é o rótulo de outro campo do bloco; o número desambigua o evento com várias mensagens.

### D9. Remover a interface ou a operação em uso

- **Opções**: remover e deixar a validação apontar; recusar dizendo onde.
- **Escolhida**: recusar, como as outras abas (`P/model/interface-usage.ts:12`, `P/definitions/operation-card.tsx`, `P/definitions/interface-card.tsx`). Remover a interface tira também a oferta dela (`P/model/interface-edits.ts:80`). A mensagem e o erro que uma operação usa são recusados pelas abas deles, com o lugar `operação "X" da interface "Y"` (`P/model/interfaces.ts:79`).
- **Por quê**: o pedido manda seguir o que as outras abas fazem. A oferta não é uso de ninguém: é parte da própria interface, com a caixa no cartão dela.

### D10. O desenho da aba

- **Opções**: a operação num formulário à parte, aberto do cartão da interface; as operações dentro do cartão da interface.
- **Escolhida**: dentro (`P/definitions/interface-card.tsx:31`, `P/definitions/operation-card.tsx:83`), sobre a seção que a aba Correlação já usa (`P/definitions/correlation-section.tsx`, com o nome mantido). A aba entra antes da "Colaboração".
- **Por quê**: a pessoa vê o serviço inteiro, e o molde é o da F5 e da F6. O teste que já existia exige a "Colaboração" como última aba (`P/definitions/definitions-dialog.spec.tsx`).

### D11. Marcar referências, um componente para dois usos

- **Opções**: copiar para os erros da operação as caixas das propriedades da chave; extrair.
- **Escolhida**: extrair `ReferenceChecks` (`P/definitions/reference-checks.tsx:24`), usado pela operação e por `P/definitions/correlation-key-card.tsx`, que perdeu o `KeyProperties`.
- **Por quê**: seria a mesma lista, com a mesma linha para a referência que não existe. A `correlation-tab.spec.tsx` passa sem mudança.

### D12. O que não tem cartão: a oferta que não existe e a repetida

- **Opções**: deixar só na lista de problemas; uma seção na aba.
- **Escolhida**: a seção "Interfaces oferecidas", que só aparece com um dos dois problemas (`P/definitions/interfaces-tab.tsx`). O `repeated-supported-interface` chega sem dono (`InterfaceRules.java:137`): `P/model/issues.ts` o reconhece como problema das definições, e a janela abre na aba certa (`P/definitions/definitions-opening.ts`).
- **Por quê**: os dois só chegam por documento importado ou gravado pela API; sem linha na tela, o erro não teria conserto.

### D13. Trocar o id de uma mensagem (item 5)

- **Opções**: escrever a troca do `operationRef` para um id que muda; levar o `operationRef` só na troca que a tela faz.
- **Escolhida**: a segunda. **Nenhuma tela troca o id de uma mensagem**: o único comando que troca id é o do item de dados (`P/model/declaration-edits.ts:228`). O que muda é a mensagem escolhida, no bloco e na definição, e o `operationRef` da plataforma vai junto (`P/model/operation-refs.ts:64`, usado em `P/model/event-types.ts:181` e em `messageChange`).
- **Por quê**: uma função sem chamador seria código morto. Quando existir a troca do id, `operationAfterMessage` é a peça a usar.

### D14. As operações na leitura da versão

- **Opções**: exigir `operations` na resposta; aceitar a falta e o formato errado como lista vazia.
- **Escolhida**: a segunda (`BO/shared/api/process-contract-readers.ts:380`).
- **Por quê**: o OpenAPI não marca o membro como obrigatório, e ele só informa: a versão continua legível, e a execução, visível.

### D15. O nome da operação no diagrama da execução

- **Opções**: ler o catálogo de atividades na tela da execução, para o título; mostrar a referência (`http.request.v1`).
- **Escolhida**: a referência para as do catálogo; o nome para as do processo e as da plataforma (`P/viewer/step-operations.ts:58`).
- **Por quê**: o título custaria uma leitura nova por abertura da execução; a referência diz a atividade e a versão exatas, que é o que quem opera confere.

### D16. O nível do bloco

- **Opções**: casar só pelo id do bloco; casar pelo caminho dos subprocessos e o id.
- **Escolhida**: o caminho e o id, com o endereço que o diagrama já usa (`stepRefOf` e `levelScope`).
- **Por quê**: os ids se repetem entre os níveis (`P/viewer/step-operations.spec.ts`, terceiro caso).

### D17. `pinKeys` das propriedades

- **Opções**: um comando novo no canvas, com `withPinnedKeys`; a regra de `withPinnedKeys` separada da gravação.
- **Escolhida**: separada, em `keysToPin` (`P/model/pinned-keys.ts:34`); `withPinnedKeys` e `P/properties/block-properties.tsx` a usam.
- **Por quê**: a regra fica num lugar só, os comandos do painel não mudam, e o nível aberto continua sendo o do canvas (o `pinDataKeys` das definições só mexe no processo principal, `P/declaration-commands.ts:109`).

### D18. `Mensagem 1` no e2e

- **Opções**: outro rótulo para a operação da mensagem; busca exata no spec.
- **Escolhida**: busca exata em `E2E/process-messages.spec.ts`, nos dois casos.
- **Por quê**: o Playwright procura por trecho, sem diferenciar maiúsculas: "Mensagem 1" passaria a achar também "Operação do serviço da mensagem 1".

## Requisitos da F7 na camada do painel

| Requisito                                  | O que a tela faz                                                                                            | Arquivo                                                                          |
| ------------------------------------------ | ----------------------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------- |
| 01:01-449, 03:03-145                       | declara, altera e remove as operações; as atividades aparecem como operações do catálogo                    | `P/definitions/operation-card.tsx:83`, `P/model/offered-operations.ts:47`        |
| 01:01-450, 03:03-146                       | documentação da interface e da operação; id e extensões lidos e gravados sem perda                          | `P/definitions/interface-card.tsx`, `P/model/draft-interfaces.ts:44`             |
| 01:01-451, 03:03-147                       | nome da operação, com o problema no cartão                                                                  | `P/definitions/operation-card.tsx`                                               |
| 01:01-452, 03:03-148                       | "Mensagem de entrada", uma só, entre as do processo                                                         | `P/definitions/operation-card.tsx`                                               |
| 01:01-453, 03:03-149                       | "Mensagem de resposta (opcional)"                                                                           | `P/definitions/operation-card.tsx`                                               |
| 01:01-454, 03:03-150                       | "Erros que a operação pode devolver", zero ou vários                                                        | `P/definitions/reference-checks.tsx:24`                                          |
| 01:01-469, 11:11-053                       | escolhe a operação na definição contida e na reutilizável, e diz qual vale sem escolha                      | `P/properties/definition-operation.tsx:28` e `:53`                               |
| 03:03-135 a 03:03-139                      | a aba "Serviços": cria, mostra, altera e remove a interface e as operações                                  | `P/definitions/interfaces-tab.tsx`, `P/definitions/interface-card.tsx:31`        |
| 03:03-140, 04:04-122, 08:08-072, 08:08-077 | a caixa "O próprio processo oferece esta interface", e a comparação de revisões com "Interfaces oferecidas" | `P/definitions/interface-card.tsx`, `P/revision-compare.tsx`                     |
| 03:03-152, 03:03-153                       | os membros do documento na leitura e na gravação; `implementationRef` é da F8                               | `P/model/draft-interfaces.ts`, `P/model/draft.ts:116`                            |
| 07:07-089                                  | a operação na tarefa automatizada, declarada ou do catálogo                                                 | `P/properties/block-operation-field.tsx:72`                                      |
| 07:07-102                                  | a operação no envio; com a declarada, a atividade, a conexão e a entrada voltam                             | `P/properties/block-operation-field.tsx:72`, `P/properties/block-fields.tsx:108` |
| 07:07-121                                  | a operação no recebimento, declarada ou da plataforma                                                       | `P/properties/block-operation-field.tsx:72`                                      |

## Códigos de validação, e onde aparecem

O texto é o do serviço, com um teste por código.

| Código                                                                                                                                                                                                                | Onde                                                        | Teste                                                     |
| --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------------------------------------------- | --------------------------------------------------------- |
| `missing-interface-name`, `repeated-interface-name`, `reserved-interface-id`, `interface-without-operations`                                                                                                          | no cartão da interface                                      | `P/definitions/interface-issues.spec.tsx`                 |
| `missing-operation-name`, `repeated-operation-name`, `reserved-operation-id`, `missing-operation-input`, `unknown-operation-input`, `unknown-operation-output`, `unknown-operation-error`, `repeated-operation-error` | no cartão da operação                                       | idem                                                      |
| `duplicate-declaration-id`                                                                                                                                                                                            | no cartão da interface ou da operação com o id              | idem                                                      |
| `unknown-supported-interface`, `repeated-supported-interface`                                                                                                                                                         | na seção "Interfaces oferecidas"                            | idem                                                      |
| `unknown-operation`, `operation-not-message`, `operation-not-callable`, `operation-activity-mismatch`, `operation-message-mismatch` (três textos)                                                                     | no campo "Operação do serviço" do bloco e na lista do bloco | `P/properties/operation-issues.spec.tsx`, primeira tabela |
| `operation-input-type`, `operation-output-type`, `operation-input-uncovered`, `operation-output-uncovered`, `operation-error-not-returned`                                                                            | na lista de problemas do bloco                              | `P/properties/operation-issues.spec.tsx`, segunda tabela  |
| `unknown-operation`, `operation-not-message`, `operation-message-mismatch` numa definição reutilizável                                                                                                                | na linha da definição                                       | `P/properties/operation-issues.spec.tsx`, última tabela   |
| os mesmos três, na definição contida no evento (`codigo:<nó>:<definição>`), só na escolha da definição que tem o problema                                                                                             | no campo "Operação do serviço da mensagem N"                | `P/properties/definition-operation.spec.tsx`              |
| `activity-missing` com operação declarada                                                                                                                                                                             | no campo "Atividade" e na lista do bloco                    | `P/properties/operation-issues.spec.tsx`                  |

## Critério de aceite de observabilidade

O critério do desenho para o painel é "cada código novo de problema tem texto em PT-BR no painel, com teste": é a tabela acima. O painel não ganhou medida, linha de log nem trace, e nenhuma chamada nova ao BFF existe: as operações vêm na leitura da versão que a tela já fazia. Quem opera vê, no painel do bloco, qual operação vale e se foi escolhida (`P/execucao/run-operation.spec.tsx`).

## Por qual tela cada recurso é usado

- **Interfaces, operações e o que o processo oferece**: Processos, editor, "Definições", aba "Serviços".
- **Operação do bloco**: Processos, editor, propriedades da tarefa automatizada, do "Enviar mensagem" e do "Receber mensagem".
- **Operação da definição de mensagem**: propriedades do evento, e "Definições", aba "Mensagens", nas definições reutilizáveis.
- **O que mudou entre versões**: Processos, "Versões", comparação de revisões.
- **A operação que vale na versão**: Processos, "Execuções", a execução, painel do bloco selecionado no diagrama.

## O que entrou nos oito arquivos comuns, linha a linha

Só acréscimo, sem mudança de ordem nem de formato do que já existia, com uma exceção: duas linhas de `P/model/declaration-edits.ts` **mudaram**, para ganhar o `export` (`:46` e `:53`). As linhas são as do arquivo como ficou.

- `P/model/declarations.ts`:
  - `:7`, o `import type` de `InterfaceDeclaration`;
  - `:144` e `:145`, `operationRef?` em `MessageEventDefinition`;
  - `:178` a `:181`, `interfaces` e `supportedInterfaceRefs` no fim de `Declarations`;
  - `:194` e `:195`, as duas listas vazias no fim de `EMPTY_DECLARATIONS`;
  - `:209` e `:210`, as duas condições no fim de `isEmptyDeclarations`.
- `P/model/draft-declarations.ts` (além da divisão, já com commit):
  - `:12`, o import de `readInterface` e `readRef`;
  - `:64` a `:73`, as duas listas no fim de `readDeclarations`.
- `P/model/draft.ts`:
  - `:100`, os dois membros lidos em `savedDeclarations`;
  - `:116` a `:119`, os dois gravados só quando têm conteúdo.
- `P/model/declaration-edits.ts`:
  - `:29`, o import de `interfaceIds` e `operationsUsing`;
  - `:46` e `:53`, `export` em `NamedNode` e em `namedNodes`, que `P/model/interface-usage.ts` usa;
  - `:95` a `:97`, os ids das interfaces e das operações em `declarationIds`;
  - `:137`, o uso pelas operações no fim de `declarationUsage`.
- `P/definitions/definitions-dialog.tsx`:
  - `:25` e `:30`, os imports de `INTERFACES_TAB` e de `InterfacesTab`;
  - `:55`, a frase da aba no comentário do componente;
  - `:99`, a aba "Serviços", e `:116` a `:118`, o conteúdo dela, antes da "Colaboração".
- `P/process-editor.tsx`, `P/editor-dialogs.tsx` e `P/process-workspace.tsx`: nada.
- `P/model/draft-items.ts`: nada.

## O que rodou

Um arquivo do Vitest por vez, pelo `heavy-run`, começando com a carga abaixo de 8: **112 arquivos de spec, 1.304 testes, todos passaram**. A rodada rodou sobre a base `6fa5b009`, antes da entrada do PR #247; a junção com a base nova não foi testada aqui. Depois dela mudaram só um comentário de `P/definitions/definitions-dialog.tsx`, o apoio `P/properties/block-operation-test-kit.tsx` e dois specs, e os cinco specs ligados a isso rodaram de novo.

- **Contagem por spec**:
  - `P/`: activity-choices 18, activity-problems 10, activity-switch 6, catalog-actions 18, comparison-view 14, declaration-commands 11, declarations-context 2, editor-dialogs 13, load-opened-process 8, open-process 9, process-editor-definitions 7, process-editor 12, revision-compare 9, simulation-run 15.
  - `P/definitions/`: collaboration-tab 25, correlation-issues 27, correlation-subscriptions 12, correlation-tab 16, definitions-dialog 27, definitions-opening 16, definitions-types 3, interface-issues 16, interfaces-tab 10, message-flow-row 12, retention-field 6.
  - `P/execucao/`: run-child 6, run-compensation 2, run-correlation 7, run-diagram-live 5, run-diagram 7, run-incident 3, run-message 9, run-operation 3, run-signal 6, runs-view 4.
  - `P/model/`: activity-inputs 7, clipboard 13, collaboration-reading 25, conversion 25, correlation-subscription-edits 12, correlation-view 8, correlation 28, data-catalog 9, data-mappings 7, declaration-edits 18, declarations 7, document 21, draft-activity 4, draft-anchors 9, draft-declarations 13, draft-event-definitions 2, draft-fields 41, draft-interfaces 5, draft 11, editing 18, event-capture 8, event-data 14, event-notation 26, event-types 10, interface-edits 9, issues 2, list-sources 2, message-criterion 15, message-tasks 14, offered-operations 9, operation-choice 11, operation-in-force 13, operation-refs 12, pinned-keys 4, subprocess 5.
  - `P/nodes/`: node-details 7, saved-drawing 2.
  - `P/properties/`: activity-fields 11, activity-inputs-editor 9, assignee-field 12, available-data 4, block-actions 5, block-events 8, block-fields-activity 9, block-operation-choice 7, block-operation-field 15, block-properties-errors 3, block-properties-flow 14, block-properties-for-each 5, block-properties-loop 3, block-properties-tasks 13, compensation-fields 15, condition-builder-group 3, data-flow-captures 2, data-flow-conditions 9, data-flow-keys 5, data-flow-mappings 6, definition-operation 8, edge-properties 11, event-definitions 26, event-fields 27, expiry-fields 13, message-criterion-note 6, message-fields 13, operation-issues 16, properties-panel 11, step-fields-summary 10, subprocess-call-field 11.
  - `P/viewer/`: document-steps 3, process-run-viewer 25, run-edge 11, run-marks 22, run-node-types 24, run-step-panel 31, step-operations 8.
  - `BO/shared/api/`: process-api-fake 17, process-api 33.
- **Cobertura dos arquivos novos** (linhas e ramos, juntando os specs acima): 100% e 100% em todos, menos `P/model/offered-operations.ts` (100% e 94,7%), `P/model/operation-choice.ts` (100% e 96,9%) e `P/properties/operation-select.tsx` (100% e 97,1%).
- **Cobertura das linhas acrescentadas nos arquivos que já existiam**: todas as linhas têm teste.
- **Ramos novos sem teste**, todos de proteção: `P/definitions/reusable-definitions.tsx:119`, `P/properties/activity-fields.tsx:101`, `P/properties/operation-select.tsx:110`, `P/model/offered-operations.ts:107`, `P/model/operation-choice.ts:139` e `BO/shared/api/process-contract-readers.ts:376`.

- **Falhou antes, passa agora**: `P/properties/data-flow-captures.spec.tsx`, "não vira a chave do bloco que o capturou". Com o `pinKeys` anterior, copiar o caminho do dado gravava `key: 'recebido'` no bloco da espera.
- **Biome** (`check`) nos 89 arquivos alterados ou novos: sem apontamento.
- **Os falsos do e2e contra o OpenAPI**, fora do navegador: a leitura da versão que `seedInterfacesProcess` publica e a de `/activity-types` passaram pelo `checkResponse` do próprio apoio (`E2E/support/openapi-contract.ts`), sem desvio. A versão traz a operação escolhida (`o-receive`, `chosen: true`) e a da atividade sem escolha (`http.request.v1`, `chosen: false`).
- `node tools/ai/check-instructions.mjs`, `check-floci-only.mjs` e `check-legacy-name.mjs`: sem apontamento.

## O que não rodou

- **Os tipos** (`tsc`, `typecheck`): não conferidos. O Vitest não confere tipos; o código e os specs foram só relidos.
- **O e2e**: `E2E/process-interfaces.spec.ts` (4 casos, novo) e `E2E/process-messages.spec.ts` (alterado) nunca rodaram num navegador.
- O `build`, a suíte inteira, o Sonar e a conferência no Floci.

## Pontos não conferidos

- As telas não foram vistas no navegador.
- **Os tipos** dos arquivos novos e alterados, inclusive os dos specs e os do apoio `P/properties/block-operation-test-kit.tsx`.
- **O campo novo diante dos specs do e2e que já existiam.** "Operação do serviço" aparece agora no painel da tarefa automatizada, do envio e do recebimento, na definição de mensagem e no painel do bloco da execução. Foram lidas as buscas por texto, rótulo, grupo, opção e região de `E2E`: a única que colidia era "Mensagem 1" (D18). As demais são exatas, ou estão num trecho da tela sem o campo, ou procuram um nome que ele não contém. É leitura, e não execução.
- **`E2E/process-interfaces.spec.ts`, segundo caso**: publica o desenho com o bloco "Consultar o pedido" sem ligação. O falso não valida por conta própria (`E2E/support/process-service/world.ts:76`), e por isso a publicação deve passar; não rodou.
- **`E2E/process-interfaces.spec.ts`, quarto caso**: clica no diagrama num bloco que não é a etapa atual, sem enquadrar. O diagrama abre com o desenho inteiro à vista (`P/viewer/run-canvas.tsx:143`), e `E2E/support/run-diagram-screen.ts` não tem apoio para o clique em outro bloco; em `E2E/process-runs.spec.ts:85`, o clique vem depois de organizar o diagrama.
- A cobertura **total** dos arquivos que já existiam: só as linhas acrescentadas foram medidas, porque a suíte inteira não rodou.

## Bloqueios

Nenhum. Nenhuma dependência nova.

## Pontos para quem orquestra

1. **Item 5, para decidir**: o pedido manda trocar o `operationRef` quando o **id** de uma mensagem muda. Nenhuma tela muda esse id hoje, e por isso não há o que ligar (D13). O que existe é a troca da mensagem escolhida. Se a intenção era outra, por exemplo uma tela nova que troque o id, ela não foi feita.
2. **Item 9b, desvio do texto do pedido**: ele cita `withPinnedKeys`, e o painel usa `keysToPin`, a mesma regra separada da gravação (D17). O teste que falhava com o código anterior passa.
3. Rodar primeiro o `typecheck` do painel e do e2e e os dois specs do e2e acima.
4. **Canvas**: `P/nodes/node-details.ts:68` escreve no bloco a mensagem escolhida, e não a operação. Está em `nodes/`, fora desta frente; nenhum requisito da F7 pede a operação no desenho.
5. **Problema sem dono**: `isDeclarationIssue` (`P/model/issues.ts`) passou a reconhecer também o `repeated-supported-interface`. Outro código que o serviço mande sem dono e seja das definições precisa entrar ali, ou a lista de problemas não leva a pessoa à janela.
6. **Achado que já existia**: um problema de correlação abre as "Definições" na aba "Itens de dados", porque `P/definitions/definitions-opening.ts` não conhece os ids da correlação. Não corrigido, por estar fora do pedido.
7. **Arquivos acima de 300 linhas** que já estavam perto ou acima e cresceram: `BO/shared/api/process-api-fake.ts` 503 (490 antes), `BO/shared/api/process-contract-readers.ts` 393 (361), `P/model/event-data.ts` 390 (389), `P/model/declaration-edits.ts` 383 (378), `P/model/conversion.ts` 353 (344), `P/model/event-types.ts` 351 (341), `P/model/declarations.ts` 331 (320), `P/properties/block-fields.tsx` 324 (313), `P/model/blocks.ts` 312 (307), `P/model/data-catalog.ts` 306 (305) e `P/model/draft.ts` 304 (299). Os que nasceram aqui ficam abaixo.
8. **O falso de `revision-diff` do e2e** não compara interfaces: a comparação está coberta por `P/revision-compare.spec.tsx`, com a resposta no formato do serviço.
9. **A junção com o PR #247**: das linhas que ele mudou, nenhuma foi tocada aqui. `P/model/draft-event-definitions.ts` nasceu da divisão, e o `isDefinitionType` está nele como na base antiga; em `P/model/data-catalog.ts`, as linhas daqui são a do import e as da `offeredData`, e as do #247 ficam em `offeredSteps`.
10. **A documentação de `docs/`** não foi tocada nem conferida; o `README.md` do painel e o `AGENTS.md` do e2e dizem o que mudou.

## Arquivos

### Painel (`apps/frontend/backoffice`)

- **Novos** (35):
  - `P/`: `activity-switch.ts` e o spec dele.
  - `P/definitions/`: `interface-card.tsx`, `interface-issues.spec.tsx`, `interfaces-tab.tsx` e o spec dele, `operation-card.tsx`, `reference-checks.tsx`.
  - `P/execucao/`: `run-operation.spec.tsx`.
  - `P/model/`: `interfaces.ts`, `interface-usage.ts` e, cada um com o spec dele, `draft-interfaces.ts`, `interface-edits.ts`, `offered-operations.ts`, `operation-choice.ts`, `operation-in-force.ts` e `operation-refs.ts`.
  - `P/properties/`: `block-operation-choice.spec.tsx`, `block-operation-field.tsx` e o spec dele, `block-operation-test-kit.tsx`, `data-flow-captures.spec.tsx`, `definition-operation.tsx` e o spec dele, `operation-issues.spec.tsx`, `operation-select.tsx`.
  - `P/viewer/`: `run-step-operations.tsx`, `step-operations.ts` e o spec dele.
- **Alterados** (45):
  - `apps/frontend/backoffice/`: `README.md`.
  - `P/`: `activity-choices.ts`, `activity-problems.ts`, `declaration-commands.ts`, `revision-compare.spec.tsx`.
  - `P/definitions/`: `correlation-key-card.tsx`, `definitions-dialog.tsx`, `definitions-opening.spec.ts`, `definitions-opening.ts`, `definitions-types.ts`, `reusable-definitions.tsx`.
  - `P/execucao/`: `run-situation.tsx`, `use-run-view.ts`.
  - `P/model/`: `activity-inputs.ts`, `blocks.ts`, `conversion.ts`, `data-catalog.ts`, `declaration-edits.ts`, `declarations-test-kit.ts`, `declarations.ts`, `draft-declarations.spec.ts`, `draft-declarations.ts`, `draft-event-definitions.ts`, `draft-fields.ts`, `draft.ts`, `event-capture.spec.ts`, `event-data.ts`, `event-types.ts`, `issues.ts`, `message-tasks.spec.ts`, `message-tasks.ts`, `pinned-keys.ts`.
  - `P/properties/`: `activity-fields.tsx`, `block-fields.tsx`, `block-properties-test-kit.tsx`, `block-properties.tsx`, `event-definition-row.tsx`, `message-fields.tsx`.
  - `P/viewer/`: `process-run-viewer.tsx`, `run-levels.tsx`, `run-step-panel.tsx`.
  - `BO/shared/api/`: `process-api-fake.ts`, `process-api.spec.ts`, `process-contract-readers.ts`, `process-contract.ts`.

### E2E (`apps/frontend/backoffice-e2e`)

- **Novos** (4): `E2E/process-interfaces.spec.ts`, `E2E/support/process-interfaces.ts`, `E2E/support/process-service/operations-in-use.ts` e `E2E/support/process-service/service-interfaces.ts`.
- **Alterados** (5): `apps/frontend/backoffice-e2e/AGENTS.md`, `E2E/process-messages.spec.ts`, `E2E/support/process-service/connection-handlers.ts`, `E2E/support/process-service/node-types.json` (cópia do golden do serviço) e `E2E/support/process-service/version-handlers.ts`.

Fora dos dois projetos, só este retorno.

## Ocorrências

- `P/nodes/element-shape.spec.tsx` falha antes e depois destas mudanças: o caso "cobre os vinte tipos do fluxo" espera 20 tipos e a tarefa de recebimento da F2 (`50cbe804`) levou o total a 21. O arquivo está em `nodes/`, que esta frente não toca: fica com quem cuida da notação.
- O scratchpad da sessão é comum: um `vt.sh` com o mesmo nome foi gravado por duas frentes, e três rodadas daqui executaram o da outra (só testes, nesta worktree). Desde então os arquivos de trabalho ficam numa subpasta própria.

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
