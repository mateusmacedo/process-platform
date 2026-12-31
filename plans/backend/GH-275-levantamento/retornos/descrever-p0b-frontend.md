# Retorno P0b (#278, frontend): tipos e assinaturas de "Descrever processo"

**Sem `tsc` e sem teste** (o pedido não permite). Rodei só o Biome nos arquivos tocados, sem problema (1 arquivo reformatado). Nada de commit. Toda função nova lança `#278`. Worktree GH-276 e este caminho de retorno vêm da mensagem de quem orquestra (o `regras-comuns.md` cita GH-322 e GH-313).

## Arquivos

Base: `apps/frontend/backoffice/src`; `desc/` = `app/(painel)/processos/description/model/`.

- Alterado (só acréscimos): `shared/api/assistance-contract.ts`.
- Novos: `desc/{item-ref,proposal-steps,proposal-selection,preview-layout,materialize,inherit-identities,origin-questions,unknown-properties,stale-proposal,assembling-block}.ts`.

## Contrato (`assistance-contract.ts`)

- `SUGGESTION_OPERATION_TYPES` / `SuggestionOperationType` (com `setDefaultBranch`), `SUGGESTION_STEP_KINDS` / `SuggestionStepKind` (`start`, `human-task`, `decision`, `approval`, `merge`, `end`; valores de `packages/process-graph/.../NodeKind.java:12,23` e `model/blocks.ts:11,23`).
- `SuggestionOperation`: todos os campos do `OperationView` (os não usados vêm `''`, `false` ou `[]`), `SuggestionQuestion`, `SuggestionPartContent { operations, openQuestions }`.
- `SuggestionPart.content` continua `Record<string, unknown>` (o leitor e o fake não mudam). Quem lê converte; nos testes, `content: { operations: [op], openQuestions: [] }`.
- `SuggestionRequest.document?: object`.
- `SUGGESTION_RESOLUTIONS`, `SuggestionResolution`, `ValidationTally`, `SuggestionResolutionBody { resolution, validation | null }`, `RESOLUTION_CONFLICT_CODE`.

## Funções, com exemplo (caso D-01)

`op(...)` abaixo é a `SuggestionOperation` com os demais campos vazios.

### `itemKey(ref: ItemRef): string` (`item-ref.ts`)

`ItemRef { nodeId, branchId?, fieldId? }`. O texto da chave é livre; o teste deve exigir só que seja estável e distinta: `itemKey({nodeId:'n3'})`, `itemKey({nodeId:'n3',branchId:'b1'})` e `itemKey({nodeId:'n3',fieldId:'b1'})` são três chaves diferentes. Nos testes, montar os mapas com `itemKey`.

### `proposalSteps(parts): ProposalStep[]` (`proposal-steps.ts`)

- Entrada: parte 1 `understanding` (sem operação); parte 2 `operation` `addStep n1 start`, trecho `''`; parte 3 `operation` `addStep n2 human-task "Informar pedido"`; parte 4 `revision`, `replaces: 3`, `addStep n2 human-task "Fazer pedido"`, trecho novo.
- Saída: `[{seq:2, operation:n1, sourceExcerpt:''}, {seq:3, operation:n2 "Fazer pedido", sourceExcerpt: o da parte 4}]`.

### `selectSteps({ steps, excluded }): { steps, dropped }` (`proposal-selection.ts`)

- `excluded: [{nodeId:'diretoria'}]`: saem o `addStep`, os `connect` que chegam ou saem dele e o `setAssignee` dele.
- `excluded: [{nodeId:'pedido', fieldId:'valor'}]`: saem o `addField`, o `setFieldRule` ligado a ele e o `setBranchComparison` que o lê (o ramo fica, e vira pendência `condition`).
- `excluded: [{nodeId:'juncao'}]`: saem a Convergência e as ligações que chegam nela e saem dela.
- Tirar a decisão tira os ramos, as comparações, o padrão e as ligações.
- `excluded: []` devolve todos, e `dropped: []`.

### `nextFreePosition(nodes): Point` (`preview-layout.ts`)

`[]` dá uma posição alinhada à grade; com blocos, `y` maior que o de todos. Os valores de coluna e folga são do P5: testar a relação, não o número.

### `materialize(params): Materialization` (`materialize.ts`)

```ts
materialize({ document, parts, levelPath: [], createId,
  identities?, positions?, excluded?, assignees? })
// -> { document, identities, positions, pending, origins }
```

- Rascunho vazio + rodada 3 do D-01: blocos Início, "Informar pedido" (campos `valor` número obrigatório, `urgente` caixa, `justificativa` texto longo com regra de visível e obrigatória), decisão com `data.automatic: true` (`model/blocks.ts:251`), ramo padrão em `data.defaultBranchId` (`model/blocks.ts:158`), com "Valor alto" (`>` 1000) e "Demais" (o padrão; operador em `model/condition-builder.ts:5`), aprovação, Convergência, "Compras", Fim e Fim de recusa; só os dois ramos da proposta (sem "Sim"/"Não").
- Sem `assignees`: aprovação e tarefas com `setAssignee` ficam com `candidates: []`, sem `assignee`; `pending` traz `{kind:'assignee', ref:{nodeId:'diretoria'}, text:'Diretoria'}`.
- `assignees.get(itemKey({nodeId:'diretoria'}))`: `{kind:'candidates', candidates:[{kind:'role', id:'r1'}]}` grava `candidates`; `{kind:'anyMember'}` não grava `candidates` e tira a pendência. `kind` é `StepCandidateKind` (`model/blocks.ts:95`): `AssigneeKind` (`'role' | 'person' | 'card-assignee'`, `:82`) ou `GroupKind` (`shared/api/access-contract.ts`). A forma gravada da condição e das regras **não foi conferida**: sai de `writeCondition`, `writePresence` e `writeFieldRule` (desenho 3.2).
- Mesmo pedido duas vezes com as `identities` e `positions` devolvidas: mesmo resultado, e `createId` não é chamado de novo.
- Prefixo das partes (bloco antes da ligação): o bloco sai sem ligação e, quando a ligação chega, não se move.
- `parts: []`: devolve o mesmo objeto `document`.
- Bloco que já existia nunca muda de posição, e a decisão existente não muda de modo.

### `inheritIdentities({ previous, parts }): { identities, positions, removed }`

Rodada anterior com "Informar pedido" (`n2` -> `id-7`, posição P); rodada nova com `addStep x9 human-task " informar  PEDIDO "`: `identities.get(itemKey({nodeId:'x9'}))` é `'id-7'` e `positions.get('id-7')` é P. Bloco sumido sai em `removed`. Normalização no P5: `normalizedText` (`shared/process/text-match`, já existe) e colapso de espaços; testar só caixa e espaços.

### `originQuestions(origins): OriginQuestion[]`

Origens com trecho não geram pergunta. Tarefa, aprovação, decisão, ramo ou campo com `sourceExcerpt: ''` geram `{kind:'item', item}`, uma cada. Início, Convergência e Fim sem trecho geram uma só `{kind:'closingBlocks', items:[...]}`. O texto da pergunta é da tela (P6).

### `unknownProperties(text): string[]`

- Documento válido de versão 1, ou com listas e textos vazios: `[]`.
- Chave `extra: 1` na raiz, num bloco, em `data` ou numa ligação: um caminho por chave. O formato do caminho é livre: testar `length`, e que contém `extra`.
- JSON que o editor não lê: `['$']`.

### `assemblingBlock(parts): string | undefined` (`assembling-block.ts`, E15)

Última parte com operação `addField` em `n2`: `'n2'`; `addStep n5`: `'n5'`; `connect`: o `nodeId` (origem); `parts: []` ou só `understanding`: `undefined`. Devolve o id temporário; a tela traduz por `identities`. Quem chama só usa com o pedido aberto.

### `isStaleProposal({ requested, current }): boolean`

`requested {revisionNumber:3, editorChange:7, levelPath:[]}` igual a `current`: `false`. Qualquer um dos três diferente: `true`.

## Decisões

| Questão                          | Opções                                                   | Escolhida e porquê                                                                                                                                                                                              |
| -------------------------------- | -------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Pasta                            | `description/model/`; `model/` do editor                 | `description/model/`, como o pedido; sem `page.tsx`, não vira rota                                                                                                                                              |
| Assinatura de `materialize`      | `(document, parts)` do desenho 3.2; objeto de parâmetros | Objeto, como `createBlock` (`block-factory.ts:128`). Mapas, seleção e responsáveis são necessários para ela ser pura e servir à prévia e ao aplicar (desenho 3.2, 3.3, 4.2 e 4.5); o retorno é um superconjunto |
| "Mapa estável por sugestão"      | estado no módulo; `identities` entra e sai               | Entra e sai: função pura                                                                                                                                                                                        |
| Chave dos mapas                  | id temporário puro; `itemKey`                            | `itemKey`: ramo e campo só são únicos dentro do bloco (`ProposedDesign.addBranch` e `addField`)                                                                                                                 |
| "Qualquer membro" x pendente     | `candidates: []` nos dois; tipo `AssigneeChoice`         | Tipo: a pendente falha fechada (E13), e a escolha explícita grava sem `candidates` (E12)                                                                                                                        |
| Pendente em bloco que já existia | gravar `[]`; não mexer                                   | **Não mexer**: E13 manda não aplicar o vínculo, e apagar candidatos existentes mudaria o que a pessoa não pediu. A pendência continua em `pending`                                                              |
| Tarefa nova sem `setAssignee`    | `[]`; sem `candidates`                                   | **Sem `candidates`**: o desenho (E13) só trata o vínculo pendente, e a validação do serviço segue valendo                                                                                                       |
| `content` tipado                 | estreitar `SuggestionPart.content`; tipo ao lado         | Ao lado: estreitar quebraria o leitor e o fake, fora deste passo                                                                                                                                                |
| Tipo de `document` no pedido     | `ProcessDocument`; `object`                              | `object`: `shared` não importa de `app`                                                                                                                                                                         |

## Para o P5 (fora deste passo, não editado): assinaturas planejadas

Os specs do P4 que as usarem ficam com o `typecheck` vermelho até o P5.

```ts
// shared/api/assistance-api.ts
export interface ResolutionCommand extends SuggestionCommand {
  readonly body: SuggestionResolutionBody;
}
// em AssistanceApi, como cancelSuggestion (a chave de idempotência vem de SuggestionCommand); POST .../resolution, 204
readonly resolveSuggestion: (command: ResolutionCommand) => Promise<ApiResult<void>>;

// processos/use-document-history.ts, no retorno do hook
editorChange: number; // começa em 0; +1 em toda troca de `present` (mudança, desfazer, refazer, fim de arrasto)

// processos/api-draft-store.ts, em ApiDraftStore, ao lado de revisionId()
readonly revisionNumber: () => number;
```

- `use-draft.ts` está na lista do P5, mas não vi mudança de assinatura necessária nele.
- O fake (`assistance-api-fake.ts`) e `client-event-routes.ts` acompanham; conferir que `document` vai no corpo do pedido.
- `shared/api/assistance-errors.ts` **não está na lista do P5**, e é onde o texto de `resolution_conflict` deve entrar: incluir na lista.
- Leitor de `content` para `SuggestionPartContent`, validando os campos.

## Fora dos meus módulos

- O ritmo de 250 ms e a pausa (desenho 3.4) ficaram para os ganchos do P6; se o qa quiser testá-los como função pura, falta a assinatura.
- Antes do P4: rodar o `typecheck` do `backoffice` (quem orquestra).
