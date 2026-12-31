# R5 (#279, frontend): tela do ajuste assistido

## Estado

**Tela montada e `assisted-rule.spec.tsx` verde (15/15).** A fiação em `ready-editor.tsx` e `editor-layout.tsx`
(fora da minha lista) apareceu na worktree sem edição minha; não recebi resposta à mensagem em que a pedi. Com ela,
o spec achou um defeito meu (o anúncio, um objeto `{text, turn}`, era renderizado direto), já corrigido em
`rule-panel.tsx`.

Para quem fez a fiação: o `editor-layout.tsx` ficou com um `{' '}` sobrando logo depois de
`<AssistedRuleProvider ...>`, que põe um nó de texto antes do `div.process-editor`. Não editei.

## Arquivos

- Novos em `assisted-rule/`: `assisted-rule.tsx`, `assisted-rule-scope.tsx`, `rule-panel.tsx`, `rule-proposal.tsx`,
  `unknown-data-notice.tsx`, `use-rule-flow.ts`, `use-rule-request.ts`, `use-suggestion-outcome.ts`, `use-cancel-on-leave.ts`, `rule-merge.ts`.
- `description/`: `use-question-rounds.ts` e `suggestion-state.ts` (novos, usados pela descrição e pelo ajuste),
  `description-panel.tsx`, `flow-notices.tsx` (novo, extraído do `description-panel.tsx`), `use-apply-proposal.ts` (opção
  `toEditor`), `proposal-panel.tsx` (`setDeadline: 'prazos'`), `use-description-flow.ts` e
  `use-preview-materialization.ts` (`activityResult` e `declarations`).
- Pontos do ajuste: `properties/branch-editor.tsx`, `form-builder/visibility-settings.tsx`,
  `properties/block-fields.tsx`, `properties/wait-deadline-field.tsx`.
- R4b: `description/model/offered-data.ts` (novo), `materialize.ts`, `materialize-state.ts`,
  `materialize-conditions.ts`, `materialize-values.ts`; `assisted-rule/model/apply-rule.ts`, `current-rule.ts`,
  `proposed-rule.ts`.

## Conferência

Um arquivo do Vitest por vez, pelo `heavy-run`, todos verdes: `assisted-rule.spec` 15, os 54 specs da raiz de
`processos/` (rodados depois da fiação), os de tela da descrição (`screen` 24, `arrival` 7, `changes` 6,
`stalled` 2, `resume` 7, `resume-unsaved` 2, `proposal-changes` 4), `block-properties-flow`, `-flow-events`,
`-tasks`, `data-flow-conditions`, `field-visibility`, `time-inputs` e os de modelo (`rule-data-types` 33,
`assisted-rule-model` 43, `materialize` 21, `materialize-deadlines` 16, `materialize-gaps` 14). Biome ok.

**Não rodou**: `tsc` (rodar `pnpm nx typecheck backoffice`), lint do Nx, build, e2e e a suíte inteira. Nada foi
conferido no navegador.

## Decisões

| Questão                              | Opções                                                                 | Escolhida                                         | Por quê e fonte                                                                                                 |
| ------------------------------------ | ---------------------------------------------------------------------- | ------------------------------------------------- | --------------------------------------------------------------------------------------------------------------- |
| Como as folhas alcançam o editor     | contexto / passar propriedades por toda a árvore                       | contexto em `assisted-rule/`                      | as folhas só recebem `commands`, `graph` e `node`                                                               |
| Aplicar                              | copiar o fluxo / reusar `useApplyProposal`                             | reusar, com `toEditor`                            | o `toProcessGraph` da descrição perde a seleção, e o painel fecharia (`process-graph.ts:48`)                    |
| Falha e dado sem garantia            | mudar `use-suggestion.ts` / ler o pedido encerrado em `assisted-rule/` | ler (`use-suggestion-outcome.ts`)                 | `use-suggestion` não expõe os dois e está fora da lista; custa um `GET` a mais                                  |
| Retomar depois de recarregar         | guardar o pedido / não guardar                                         | não guardar                                       | a chave de `request-guard.ts` abriria o painel de descrição; o desenho não pede retomada                        |
| Sair do elemento com pedido em curso | deixar correr / cancelar                                               | cancelar; a proposta pronta se perde sem desfecho | ninguém mais a espera                                                                                           |
| Ramo padrão                          | componente com aviso / o texto que o editor já mostra                  | o texto do editor, sem ação                       | `branch-editor.tsx` já diz "Caminho padrão"; o desenho 2.5 pede "Este é o caminho padrão" (**texto diferente**) |
| Ramo fora de decisão                 | oferecer / só na decisão                                               | só em `decision`                                  | desenho 2.1, "Ramo de decisão"                                                                                  |
| Decisão manual                       | marcar antes de aplicar / oferecer depois                              | aviso na proposta e botão depois de aplicar       | marcar antes muda o desenho e torna a proposta obsoleta                                                         |
| Regra de subcampo de grupo           | oferecer / não                                                         | não                                               | o alvo é buscado nos campos do bloco                                                                            |
| Saída calculada de subprocesso       | sempre texto / tipo pelo valor                                         | pelo valor (número e booleano sem aspas)          | `rule-data-types.spec.ts`                                                                                       |
| Medida de abandono no painel         | `useAbandonReport` / nada                                              | nada                                              | o desfecho (`applied`, `discarded`, `obsolete`) já é registrado no servidor                                     |

## Observabilidade

A tela não registra nada novo: o pedido, o cancelamento e o desfecho (`applied`, `discarded`, `obsolete`) passam pela
API de assistência que a descrição já usa, e as medidas são as do servidor. Não há sinal de abandono do ajuste.

## Riscos e sobras

- **Servidor (do `qa-279r4b.md`, lido por ele no código, não conferido por mim)**: a assistência monta os dados sem o
  catálogo de atividades nem as capturas, então pode recusar com `UNKNOWN_DATA` o resultado de atividade e o dado de
  evento ou mensagem, e tratar o resto como texto. A correção no painel pode não bastar: conferir no backend.
- Se a leitura do pedido encerrado falhar, o "Aplicar" libera e os avisos de dado sem garantia e a falha
  `unknown_data` não aparecem, sem aviso.
- O pedido (base, `payloadOfText`, `suggestion.request`) continua escrito nos dois fluxos (`use-description-flow.ts`
  e `use-rule-request.ts`): a descrição leva guarda de retomada e o ajuste não.
- `useDescriptionFlow` segue acima de 80 linhas (220), como já estava; só encolheu.

## Fora do que o desenho pede (não feito)

- "Os parâmetros se editam no construtor de sempre, sobre a proposta" (2.7): a proposta só mostra antes e depois; a
  edição é no construtor, depois de aplicar.
- "Testar antes de aplicar": parte 5.
- Nenhum teste de tela cobre: perguntas, obsolescência, `unknown_data`, avisos, "Valor interpretado", cancelamento ao
  sair e o botão "Decidir sozinho" (papel do qa).
- O ajuste, inclusive o da janela do formulário, usa o nível aberto no editor; não conferido dentro de subprocesso.
