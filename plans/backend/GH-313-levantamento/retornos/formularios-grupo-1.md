# Retorno do backend: grupo com todos os tipos (passo C1), #352

**Java não foi compilado nem testado.** Gradle, nx, javac e JUnit ficaram fora, e o Spotless também. Sem commit e sem `git add`. Tudo abaixo foi conferido só por leitura.

## Entregue (escrito)

1. Subcampo aceita texto longo, lista e arquivo, com as validações do campo do topo; grupo dentro de grupo segue recusado.
2. Condição no subcampo com `formulario.<campo>` (anterior ao grupo) e `linha.<campo>` (anterior na mesma linha), na publicação e no preenchimento. A regra de linha existe num lugar só: `RowRules`.
3. Endereço `<grupo>/<linha>/<subcampo>` (linha a partir de 1): `CellAddress`, erros da decisão, vereditos e "não conferido".
4. `task`: conferência em lote na decisão (valores distintos, teto 50, `429`, indisponível segue a regra de cada campo); arquivo em célula pelo mesmo caminho do arquivo do topo.
5. Teto de 100 KiB por grupo na decisão, na resolução de incidente e na simulação.
6. Opção citada também em `linha.<campo>` (`ChoiceOptions.ofRow`).
7. Contratos `task.dispatched.v1` e `task.decided.v1` e `task/openapi` atualizados de forma aditiva.
8. Log `field_check_batch workspaceId= taskId= cells= distinct= result= durationMs=`, sem valor de campo.

## Atenção antes da esteira

- `packages/contracts/examples/task.dispatched.v1/invalid/group-field-with-list-subfield.json` passa a ser **válido** (subcampo `list` com `itemType`). O teste de contratos vai falhar: trocar o exemplo (por exemplo, subcampo `group`). Não editei, é teste.
- Testes que esperam o comportamento antigo: `GroupFieldRulesTest` (mensagens e `subfield-visibility`), `FieldCheckRulesTest` (`field-check-in-group`), `FileFieldRulesTest` (`invalid-subfield-type` para arquivo) e, se houver, o do `RunFieldCompiler` que espera o `visibleWhen` removido do subcampo.
- Painel (`form-builder/group-settings.tsx:53`) ainda lista os códigos antigos: é do frontend.

## Decisões (para o relatório)

| Questão                                | Opções                                                           | Escolhida e porquê                                                                                                                         |
| -------------------------------------- | ---------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------ |
| Onde mora a condição de linha          | copiar em `task`, `run` e simulação; um lugar no `process-graph` | `RowRules`, chamado por `FormVisibility.read`                                                                                              |
| Raiz `linha`                           | raiz própria no CEL; chave dentro de `formulario`                | `ExpressionEngine.ROW_ROOT`, só no dialeto de regra de formulário; `Scope` ganhou `row`, com construtor antigo                             |
| Teto de 100 KiB                        | no interpretador; só nas bordas do pedido                        | bordas: o replay do histórico não muda                                                                                                     |
| Histórico antigo                       | flag de versão; nada                                             | nada: a publicação recusava condição, tipos não escalares e conferência em subcampo, então nenhuma versão publicada tem os atributos novos |
| Texto em linha                         | sem teto; 200 nos itens de lista                                 | 200 nos itens de lista da linha; `long-text` sem teto próprio (vale o de 100 KiB)                                                          |
| Teto de 5 conferências por etapa       | só topo; topo e subcampos                                        | soma os dois                                                                                                                               |
| Lote                                   | sempre; só com célula                                            | só com célula: sem grupo, a decisão age como antes; com célula, os campos do topo entram no mesmo lote e nos 50                            |
| Porta do conferidor                    | mudar `check`; método novo com padrão                            | `checkAll(Batch)` com implementação padrão: o dublê atual compila                                                                          |
| Arquivo em célula                      | `fieldId` composto; id do subcampo com `groupId`                 | id do subcampo, com `groupId` opcional nos pedidos (3.2 do desenho)                                                                        |
| Tipos de retorno de script             | usar `SUBFIELD_TYPES`; conjunto próprio                          | `ScriptBlocks.RESULT_TYPES`, para o script não ganhar lista nem arquivo                                                                    |
| Dado do processo com arquivo em célula | referência inteira; só o nome                                    | só o nome (`FileReference.asRead` recursivo)                                                                                               |

## Assinaturas novas, para a qa

- `GroupRows.read(StepField, Object, RowRules)`; o record ganhou `missingAt` e `invalidAt`.
- `RowRules.ALL`, `RowRules.shown(subfields, cells)`, `FormVisibility.read(fields, values, expressions)` com `View.rowsOf(group)`.
- `GroupCells.withoutHidden`, `GroupSize.exceeds` e `firstOversized`, `CellAddress.of(grupo, linha, sub)`.
- `PendingCheck(..., boolean cell)`, `FieldChecker.checkAll(Batch(workspace, task, fields, cells, person))`, `FieldChecks.MAX_DISTINCT_VALUES`.
- `TaskForm.typedCheck(Optional<String> groupId, fieldId, value)` e `fileRules(groupId, fieldId)`.
- `CheckTaskField.Command` e `SendTaskFile.Command` ganharam `groupId`; o construtor antigo segue.
- `TaskError.tooManyCheckedValues` (`400 too_many_checked_values`) e `TaskError.invalidInput(message, fields)`.
- `ActivityWorkerClient.checkBatch`.

## Casos a provar

- Publicação: `linha.` posterior, inexistente ou o próprio; `formulario.` do próprio grupo ou posterior; opção inexistente em `linha.<campo>`; lista sem `itemType`; arquivo sem tipos; 6 conferências somando subcampos; conexão citada só em subcampo.
- Decisão: subcampo oculto não é cobrado, conferido nem gravado; erros com endereço; 51 valores distintos; repetidos contam 1; `429`; lote indisponível com `block` e com `allow`; prazo de 8 s.
- Arquivo: envio com `groupId`, referência na célula, arquivo de outra tarefa recusado, arquivo da célula mantido depois da decisão.
- Teto: grupo acima de 100 KiB na decisão, na confirmação de incidente e na simulação; lista do topo não é afetada na simulação.
- Compatibilidade: definição, versão, tarefa e execução antigas; replay de histórico antigo.
- `run`: `task.decided.v1` com lista e arquivo em célula até os dados da execução.

## Não conferido e o que falta

- Compilação e testes de tudo.
- Ida e volta na persistência (`task-persistence`, `run-persistence`) de subcampo com `itemType`, `file` e `check` e de célula com arquivo: li o `StepDataValues`, que aceita; não li os mapeadores.
- `process/openapi` e `run/openapi` não foram alterados (não vi formato novo neles; conferir pela geração).
- Passo D (conferência e exceção na resolução de incidente): não feito. Ponto de encaixe em `ProcessRun.requireFits`, junto de `requireGroupSizes`.
- Sem medida ou span novo para o lote além do log.

## Rodar (quem orquestra)

`spotlessApply` e `testClasses`/`test` de `process-cel`, `process-graph`, `process-document`, `process-core`, `process`, `task-core`, `task`, `task-consumer`, `task-persistence`, `run-core`, `run`, `run-worker` e `run-persistence`; testes de `packages/contracts`; `contracts:sync-go`; geração do OpenAPI de `process`, `task` e `run`.
