# GH-179, fatia F1: retorno da camada painel e e2e

Siglas: `P/` = `apps/frontend/backoffice/src/app/(painel)/processos/`; `S/` = `apps/frontend/backoffice/src/`. Raiz: ``.

## Resumo

- Painel da F1 implementado: diálogo "Definições" (abas Itens de dados e Erros), erro no Fim de erro e na borda, notação, documento, simulação, execução, intervenções, comparação e códigos de validação.
- e2e: `process-definitions.spec.ts` e `process-errors.spec.ts` novos, falsos atualizados e catálogo copiado igual do golden. **Não rodados.**
- Vitest: os specs afetados passam, um arquivo por vez: os 96 que importam módulos alterados e, depois, os novos e os irmãos dos arquivos alterados, com a junção da cobertura sem falha.
- Cobertura do que foi alterado ou criado, medida com os specs afetados: linhas 99,27% e ramos 96,20%.
- Biome limpo no painel e no e2e; `check-instructions`, `check-floci-only` e `check-legacy-name` ok.

## Decisões

### D1. Forma das definições no painel

- **Opções:** (a) tipos próximos do formato do documento no OpenAPI; (b) modelo próprio de tela convertido na gravação
- **Escolhida:** (a), com `extensionElements` preservado (sem edição) e `declarations` omitido quando nada é declarado
- **Por quê:** o que o painel não edita não pode se perder na regravação, e um documento sem definições continua com o mesmo texto
- **Fonte:** `apps/backend/process/openapi/openapi.yaml`; `P/model/declarations.ts`

### D2. Rascunho com entrada inválida nas definições

- **Opções:** (a) descartar a entrada e contar o ajuste; (b) recusar o documento
- **Escolhida:** (a)
- **Por quê:** é o que os demais leitores do rascunho fazem
- **Fonte:** `P/model/draft-fields.ts`, `P/model/draft-declarations.ts`

### D3. Ordem das entradas e saídas do evento

- **Opções:** (a) reordenar pela ordem das definições do bloco; (b) manter a ordem de criação
- **Escolhida:** (a)
- **Por quê:** o `process` recusa fora de ordem (`event-input-order`, `event-output-order`)
- **Fonte:** códigos de validação do `process`; `P/model/event-data.ts`

### D4. Renomear id de item e nome de campo

- **Opções:** (a) gravar o id só ao sair do campo e atualizar `structureRef`; nome de campo não reescreve mapeamentos; (b) gravar a cada tecla e reescrever referências
- **Escolhida:** (a)
- **Por quê:** um id em digitação colidiria com outro; mapeamento órfão é apontado pela validação
- **Fonte:** `P/definitions/committed-field.tsx`, `P/model/declaration-edits.ts`

### D5. Remover o que está em uso

- **Opções:** (a) recusar e dizer onde é usado; (b) remover em cascata
- **Escolhida:** (a)
- **Por quê:** o desenho pede a recusa com os lugares
- **Fonte:** desenho, seção 4.10

### D6. Ids e nomes gerados

- **Opções:** (a) legíveis e numerados (`estrutura_1`, `erro_1`, `ERRO_1`); (b) ids opacos
- **Escolhida:** (a)
- **Por quê:** a pessoa vê o id do item e o código do erro
- **Fonte:** `P/model/declaration-edits.ts`

### D7. Evento com mais de uma definição

- **Opções:** (a) marcador múltiplo; (b) marcador da primeira definição
- **Escolhida:** (a)
- **Por quê:** é o evento Multiple do BPMN
- **Fonte:** desenho, seções 3 e 4; `P/model/block-notation.ts`

### D8. `eventDefinitionTypes` do catálogo

- **Opções:** (a) o painel decide pelo tipo do bloco (fim e borda); (b) passar a ler o campo novo do catálogo
- **Escolhida:** (a)
- **Por quê:** na F1 só o erro existe, em fim e borda; o campo não tinha consumidor
- **Fonte:** `P/properties/block-properties.tsx`

### D9. Rótulo da confirmação no erro sem captura

- **Opções:** (a) "Encerrar o caminho" (botão "Encerrar caminho"); (b) "Confirmar resultado"
- **Escolhida:** (a)
- **Por quê:** a resolução não leva valores e o efeito é terminar o caminho
- **Fonte:** `apps/backend/run` (causa `unhandled-error`); `P/intervencoes/incident-resolution-dialog.tsx`

### D10. Observação na resolução "Registrar como falha"

- **Opções:** (a) não oferecer o campo; (b) oferecer
- **Escolhida:** (a)
- **Por quê:** o servidor ignora a observação no `fail`
- **Fonte:** relatório do núcleo e `apps/backend/run`

### D11. Erro no diagrama da execução

- **Opções:** (a) registros "Erro lançado" e "Erro capturado" na etapa; (b) estado visual novo no bloco
- **Escolhida:** (a)
- **Por quê:** reusa a trilha por etapa que a tela já tem
- **Fonte:** `P/viewer/run-step-records.tsx`, `P/execucao/run-error-events.ts`

### D12. Adicionar ou escolher uma definição

- **Opções:** (a) preencher as entradas obrigatórias da carga; (b) deixar vazio
- **Escolhida:** (a)
- **Por quê:** o bloco não nasce reprovado por falta de entrada
- **Fonte:** `P/properties/event-definitions.tsx`

### D13. Desfazer das escolhas e da digitação

- **Opções:** (a) `updateBlock` com `typing` (nulo não junta no desfazer); (b) juntar sempre pelas chaves alteradas
- **Escolhida:** (a)
- **Por quê:** duas escolhas seguidas são dois passos; a digitação continua um passo só
- **Fonte:** `P/edit-commands.ts`

### D14. Interrupção na borda com erro

- **Opções:** (a) travar "Interrompe" marcado e limpar as definições de erro ao trocar para prazo; (b) deixar desmarcar e só mostrar o problema
- **Escolhida:** (a)
- **Por quê:** no BPMN a borda de erro sempre interrompe, e o `process` recusa o contrário
- **Fonte:** ADR 0016; `non-interrupting-error-boundary`; `P/properties/event-fields.tsx`

### D15. `RevisionComparison.declarations`

- **Opções:** (a) opcional; (b) obrigatório
- **Escolhida:** (a)
- **Por quê:** a comparação sem definições continua válida
- **Fonte:** `S/shared/api/process-contract.ts`

### D16. Simulação com atividade e erro sem captura

- **Opções:** (a) formulário "Falha da atividade" na etapa que espera atividade e cartão com "Confirmar erro" na etapa do erro sem captura; (b) só a conclusão de sempre
- **Escolhida:** (a)
- **Por quê:** sem isso o erro da atividade não se simula pela tela
- **Fonte:** resposta de simulação do `process`; `P/simulation-failure.tsx`, `P/simulation-step.tsx`

### D17. Contrato e leitores dos efeitos de erro

- **Opções:** (a) arquivos próprios; (b) somar aos arquivos existentes
- **Escolhida:** (a)
- **Por quê:** limite de ~300 linhas por arquivo
- **Fonte:** rule `file-size-limits`

### D18. Falso do `run` no e2e

- **Opções:** (a) oferecer `fail` só com `acceptsFailure: true`, `runs.throwUncaughtError` em `error-events.ts`, confirmar o erro encerra o caminho e o `fail` abre `activity-failed` com `effect_uncertain`; (b) oferecer `fail` em todo efeito incerto
- **Escolhida:** (a)
- **Por quê:** espelha o servidor (só execuções com a semântica nova) e não muda as opções que os specs existentes esperam
- **Fonte:** `InterpreterWorkflow.java` (`openActivityIncident`)

### D19. Teste com rótulo repetido

- **Opções:** (a) consultar pelo papel `combobox`; (b) trocar o rótulo da tela
- **Escolhida:** (a), depois de o teste falhar com "Found multiple elements"
- **Por quê:** o rótulo da tela está certo; a consulta é que era ambígua
- **Fonte:** `P/definitions/definitions-dialog.spec.tsx`

### D20. Medir a cobertura sem rodar a suíte

- **Opções:** (a) um arquivo de teste por vez com o relator `blob` e junção; (b) suíte inteira; (c) não medir
- **Escolhida:** (a)
- **Por quê:** a suíte inteira é proibida nesta fatia e a meta é de 90% no que foi criado
- **Fonte:** instrução da fatia; `vitest.config.mts`

### D21. Ramo inalcançável em `createErrorFor`

- **Opções:** (a) remover o `??` que nunca roda; (b) testar por dublê
- **Escolhida:** (a)
- **Por quê:** o valor é calculado antes, sem ramo morto
- **Fonte:** `P/declaration-commands.ts`

### D22. Documentar no README do painel

- **Opções:** (a) acrescentar Definições, a pasta `definitions/` e as resoluções novas; (b) deixar
- **Escolhida:** (a)
- **Por quê:** a rule manda documentar na mesma entrega e o README está na lista de arquivos
- **Fonte:** rule `process-enforcement`; `apps/frontend/backoffice/README.md`

### D23. Cobertura do e2e novo

- **Opções:** (a) um spec para criar definições pela tela e outro para lançar, capturar, simular e resolver, com o processo já semeado com o erro; (b) um spec único que cria tudo pela tela
- **Escolhida:** (a)
- **Por quê:** cada teste falha por um motivo só
- **Fonte:** desenho, linha E2E da F1

### D24. Golden do catálogo com tipos da F2

- **Opções:** (a) copiar o golden igual, com `escalation` em `eventDefinitionTypes`; (b) copiar só o que é da F1
- **Escolhida:** (a)
- **Por quê:** o `AGENTS.md` do e2e manda cópia igual, sem edição à mão
- **Fonte:** `apps/frontend/backoffice-e2e/AGENTS.md`

### D25. Biome no repositório inteiro por engano

- **Opções:** (falha registrada) o `heavy-run` expandiu `"${files[@]}"` para vazio e o `biome check --write` rodou em tudo
- **Escolhida:** daí em diante, caminhos literais dentro do `heavy-run`
- **Por quê:** único arquivo fora da lista alterado: `apps/backend/process/src/test/resources/node-types.json` (só formatação; já entrou no commit `bc2ba54fb`, feito por quem orquestra)
- **Fonte:** saída do Biome: "Fixed 29 files"

## Requisitos da F1 na camada do painel

| Requisito                     | Assunto                                                                   | No painel                                                                                       | Arquivos                                                                                                      |
| ----------------------------- | ------------------------------------------------------------------------- | ----------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------- |
| 01:01-459, 460, 461           | Error como classe de apoio executável                                     | declaração de erros do processo, gravada no rascunho e publicada                                | `P/definitions/errors-tab.tsx`, `error-card.tsx`, `P/model/declarations.ts`, `draft-declarations.ts`          |
| 02:02-135                     | Error                                                                     | declarar, lançar no Fim de erro e capturar na borda                                             | `P/properties/event-definitions.tsx`, `event-definition-row.tsx`, `new-error-form.tsx`                        |
| 02:02-136                     | Error com ItemDefinition                                                  | aba Itens de dados, estrutura no erro e carga no lançamento e na captura                        | `P/definitions/items-tab.tsx`, `item-card.tsx`, `P/properties/event-payload-fields.tsx`                       |
| 02:02-137                     | geração do erro pela falha da atividade                                   | simulação da falha, linha do tempo "lançado pela atividade" e resolução "Registrar como falha"  | `P/simulation-failure.tsx`, `S/shared/process/error-timeline-text.ts`, `incident-text.ts`                     |
| 02:02-138                     | herança de BaseElement                                                    | id e documentação editáveis; `extensionElements` preservado                                     | `P/definitions/documentation-field.tsx`, `P/model/draft-declarations.ts`                                      |
| 02:02-139, 140, 141           | structureRef, name e errorCode                                            | campos "Dados que o erro leva", "Nome" e "Código"                                               | `P/definitions/error-card.tsx`                                                                                |
| 03:03-122                     | XSD tError                                                                | mesmos atributos no documento                                                                   | `P/model/declarations.ts`                                                                                     |
| 07:07-216                     | atividade no estado Failed                                                | registros da etapa no diagrama e intervenção                                                    | `P/viewer/run-step-records.tsx`, `P/execucao/run-error-events.ts`, `run-step-states.ts`                       |
| 07:07-233                     | falha do serviço na ServiceTask                                           | código da falha na simulação e na linha do tempo                                                | `P/simulation-failure.tsx`, `simulation-trail-text.ts`                                                        |
| 09:09-104, 106                | definição com ItemDefinition; par definição e entrada ou saída            | entradas por campo no lançamento e chave dos dados na captura, por definição                    | `P/properties/event-payload-fields.tsx`, `P/model/event-data.ts`                                              |
| 09:09-105                     | várias definições no evento                                               | lista de erros do bloco e marcador múltiplo                                                     | `P/properties/event-definitions.tsx`, `P/block-symbol.tsx`, `P/nodes/event-node.tsx`                          |
| 09:09-107, 108                | lançamento sem DataInput e captura sem DataOutput                         | erro sem estrutura não oferece carga nem chave                                                  | `P/model/event-data.ts`                                                                                       |
| 10:10-005                     | lançamento implícito e explícito                                          | Fim de erro (explícito) e falha de atividade (implícito), com a origem na trilha                | `S/shared/process/error-timeline-text.ts`                                                                     |
| 10:10-012                     | criticidade do erro                                                       | borda com erro trava a interrupção                                                              | `P/properties/event-fields.tsx`, `P/model/exceptions.ts`                                                      |
| 10:10-031, 032, 041, 042      | eventDefinitionRefs e eventDefinitions, na captura e no lançamento        | definições no bloco e reutilizáveis, em fim e borda                                             | `P/properties/event-definitions.tsx`, `P/definitions/reusable-definitions.tsx`                                |
| 10:10-158, 159                | efeito no escopo e captura                                                | trilha da simulação e linha do tempo com lançado, capturado e propagado                         | `P/simulation-trail-text.ts`, `S/shared/process/timeline-text.ts`                                             |
| 10:10-160                     | erro sem captura                                                          | causa "erro sem captura", só "Encerrar o caminho"; cartão na simulação                          | `P/intervencoes/incident-resolution-dialog.tsx`, `S/shared/process/incident-text.ts`, `P/simulation-step.tsx` |
| 10:10-243                     | casamento na borda                                                        | "Qualquer erro" ou um erro declarado; problemas de validação no bloco                           | `P/properties/event-definition-row.tsx`, `P/validation-issues.ts`                                             |
| 11:11-001, 002, 005, 008, 009 | EventDefinition, subtipos, subconjuntos, reutilizável ou contida, herança | tipo `error` na F1, com as duas formas                                                          | `P/model/declarations.ts`, `P/definitions/reusable-definitions.tsx`                                           |
| 11:11-010                     | Error, Escalation, Signal e Message EventDefinition                       | só a de erro nesta camada; as outras são das fatias seguintes (o painel da F2 ainda não existe) | `P/properties/event-definitions.tsx`                                                                          |
| 11:11-033, 034                | ErrorEventDefinition e `error [0..1]`                                     | `errorRef` opcional na borda ("Qualquer erro") e na definição reutilizável                      | `P/properties/event-definition-row.tsx`                                                                       |

Os 36 requisitos da F1 aparecem na tabela. O efeito no motor é do núcleo e da execução; aqui está só a parte de tela. Os casos da suíte de conformidade não são desta camada.

## Não testado e não compilado

- Os dois specs de e2e novos e os falsos alterados: não rodados nem conferidos pelo compilador (proibido nesta fatia).
- `tsc` e `next build`: não rodados. O painel não tem `typecheck` próprio e o Vitest não confere tipos; pode haver erro de tipo que só o build mostra.
- Os guias de `node_modules/next/dist/docs/` não foram lidos: as mudanças são componentes de cliente e funções puras, sem API nova do Next.
- Nenhuma conferência no navegador nem contra o serviço real (o Floci está parado; é do fim da entrega).
- Suíte inteira do painel: não rodada; a meta global de cobertura é medida pela esteira.
- Acessibilidade por teclado: conferida só por papéis e rótulos nos testes, sem navegação real.

## Para as outras camadas

- Documento: `declarations` = `{ typeLanguage, itemDefinitions[{ id, kind, collection, structure?, documentation?, extensionElements? }], errors[{ id, name, errorCode?, structureRef?, ... }], eventDefinitions[{ id, type: "error", errorRef?, ... }] }`, omitido quando vazio; no bloco, `eventDefinitions`, `eventDefinitionRefs`, `eventInputs[{ definitionId, mappings[{ id, key, expression }] }]` e `eventOutputs[{ definitionId, key }]`.
- `run`: causa `unhandled-error` (só `confirm`, sem valores) e resolução `fail` (o painel não envia observação).
- F2: o painel descarta os efeitos de simulação de tipo desconhecido (`escalation-*`) sem derrubar a simulação, mostra o tipo cru dos fatos de linha do tempo que não conhece e não tem as definições de escalação.
- e2e: `IncidentRecord.acceptsFailure`, `runs.throwUncaughtError(...)` e `runs.activities.fail({ ..., acceptsFailure: true })`.
- As decisões acima precisam entrar em `plans/backend/13-relatorio-de-decisoes.md` (fora da lista desta camada).

## Arquivos

### Novos (49)

- `apps/frontend/backoffice-e2e/src/process-definitions.spec.ts`
- `apps/frontend/backoffice-e2e/src/process-errors.spec.ts`
- `apps/frontend/backoffice-e2e/src/support/execution/error-events.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/declaration-commands.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/declaration-commands.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/declarations-context.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/declarations-context.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/committed-field.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/committed-field.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/definitions-button.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/definitions-dialog.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/definitions-dialog.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/definitions-types.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/definitions-types.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/documentation-field.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/error-card.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/errors-tab.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/item-card.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/item-structure-fields.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/items-tab.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/property-fields.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/definitions/reusable-definitions.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-error-events.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-error-events.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/declaration-edits.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/declaration-edits.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/declarations-test-kit.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/declarations.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/declarations.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/draft-declarations.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/draft-declarations.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/event-capture.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/event-data.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/event-data.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/event-notation.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/block-properties-errors.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/event-block.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/event-definition-row.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/event-definitions.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/event-definitions.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/event-payload-fields.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/new-error-form.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/simulation-failure.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/simulation-failure.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/viewer/run-step-records.spec.tsx`
- `apps/frontend/backoffice/src/shared/api/process-simulation-error-contract.ts`
- `apps/frontend/backoffice/src/shared/api/process-simulation-error-readers.spec.ts`
- `apps/frontend/backoffice/src/shared/api/process-simulation-error-readers.ts`
- `apps/frontend/backoffice/src/shared/process/error-timeline-text.ts`

### Alterados (73)

- `apps/frontend/backoffice-e2e/AGENTS.md`
- `apps/frontend/backoffice-e2e/src/support/execution/activity-ends.ts`
- `apps/frontend/backoffice-e2e/src/support/execution/incident-resolution-effects.ts`
- `apps/frontend/backoffice-e2e/src/support/execution/incident-resolution-rules.ts`
- `apps/frontend/backoffice-e2e/src/support/execution/incidents.ts`
- `apps/frontend/backoffice-e2e/src/support/execution/process-runs.ts`
- `apps/frontend/backoffice-e2e/src/support/execution/records.ts`
- `apps/frontend/backoffice-e2e/src/support/process-service/node-types.json`
- `apps/frontend/backoffice/README.md`
- `apps/frontend/backoffice/src/app/(painel)/processos/block-symbol.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/block-symbol.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/comparison-view.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/comparison-view.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/edit-commands.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/editor-dialogs.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/editor-dialogs.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/editor-document.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/editor-opening.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-step-states.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/execucao/run-step-states.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/intervencoes/incident-resolution-activity.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/intervencoes/incident-resolution-dialog.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/block-notation.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/block-specs.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/blocks.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/clipboard.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/conversion.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/data-catalog.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/document.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/draft-fields.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/draft.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/exceptions.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/issues.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/model/issues.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/nodes/event-node.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/nodes/node-details.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/process-editor.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/available-data.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/block-actions.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/block-fields.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/block-properties.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/condition-builder.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/event-fields.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/issue-list.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/panel-commands-test-kit.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/properties/panel-commands.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/revision-compare.spec.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/revision-compare.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/simulation-dialog.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/simulation-run.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/simulation-step-details.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/simulation-step-details.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/simulation-step.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/simulation-trail-text.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/simulation-trail-text.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/use-process-editor.spec.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/use-process-editor.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/validation-issues.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/viewer/run-levels.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/viewer/run-step-records.tsx`
- `apps/frontend/backoffice/src/app/(painel)/processos/viewer/step-details.ts`
- `apps/frontend/backoffice/src/app/(painel)/processos/viewer/use-run-levels.ts`
- `apps/frontend/backoffice/src/shared/api/process-contract-readers.ts`
- `apps/frontend/backoffice/src/shared/api/process-contract.ts`
- `apps/frontend/backoffice/src/shared/api/process-simulation-contract.ts`
- `apps/frontend/backoffice/src/shared/api/process-simulation-readers.ts`
- `apps/frontend/backoffice/src/shared/api/process-simulation-trail-readers.ts`
- `apps/frontend/backoffice/src/shared/api/run-incident-contract.ts`
- `apps/frontend/backoffice/src/shared/process/incident-text.spec.ts`
- `apps/frontend/backoffice/src/shared/process/incident-text.ts`
- `apps/frontend/backoffice/src/shared/process/step-marks.ts`
- `apps/frontend/backoffice/src/shared/process/timeline-text.spec.ts`
- `apps/frontend/backoffice/src/shared/process/timeline-text.ts`
