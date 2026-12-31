# Retorno: prévia do desenho (31/12/2026)

Pedido: [achados-da-conferencia.md](../pedidos/achados-da-conferencia.md). O conferente desta parte foi interrompido e não deu parecer.

## Causa

Parte A, três causas provadas por leitura do código, sem execução. Os caminhos partem de apps/frontend/backoffice/src/app/(painel)/processos/.

1. Câmera parada no fim da geração. `usePreviewCamera` só chama `fitView` quando a prévia vira `undefined`, ou seja, ao aplicar ou descartar (description/use-preview-canvas.ts:116-119). `CanvasPreview` não leva sinal de "geração terminou" (description/canvas-preview.ts), então em `ready` a câmera fica onde o último `setCenter` a pôs (use-preview-canvas.ts:120-137). O efeito visto, os dois últimos blocos, não foi conferido na tela.

2. Ligação da recusa atrás de "Fim". A prévia é uma coluna única (description/model/preview-layout.ts:7-15), e `canvasPreviewOf` desenha o `chosen.document` sem organizar (description/use-description-flow.ts:193-202). A organização só acontece ao aplicar (use-description-flow.ts:157; description/described-level.ts:12-19). Na D-01, "Fim" (n7) entra antes de "Fim de recusa" (n8) (apps/frontend/backoffice-e2e/src/support/process-description/d01-parts.ts:181-182), e a ligação n4 `rejected` -> n8 (d01-parts.ts:190) atravessa o n7.

3. Desenho some entre rodadas. `ask` chama `preview.startRound()` e `forget()` (use-description-flow.ts:98-99), que chama `suggestion.reset()` (:84). O `request` ainda chama `tracking.forget()` (apps/frontend/backoffice/src/shared/hooks/use-suggestion.ts:129). Sem partes, o documento materializado é o mesmo (description/model/materialize.ts:79-94), `changed` é falso (use-description-flow.ts:62-63) e o canvas fica nulo. A prévia vira `undefined`, o que ainda dispara `fitView` sobre o nível vazio (use-preview-canvas.ts:116-119). Os cerca de 7 s não foram medidos.

## Evidência

- Referência do grafo: `arrangeLevel`/`autoLayout` devolvem objetos novos. `usePreviewNodes` faz setState durante o render quando `view.source !== nodes` (description/use-preview-canvas.ts:58-64), e `nodes` é memo de `graph.nodes` (process-canvas.tsx:93-101). Organizar fora de um `useMemo` entraria em laço. Dentro do memo do canvas (use-description-flow.ts:193-202), a referência só muda quando uma dependência muda.
- O canvas chega ao editor por `useLayoutEffect` com `[canvas, onPreview]` (description/description-panel.tsx:90-93). Se `chosen` mudasse a cada render, o código atual já entraria em laço. O valor das opções de atividade é um `useMemo` (use-activity-choices.ts:119), passado em process-workspace.tsx:151 e :182. Não rastreei as dependências dele.
- Idempotência com o aplicar: o aplicar usa `describedLevel(path)({current, proposed: chosen.document})` (use-description-flow.ts:157). Se a prévia chamar a mesma função sobre a mesma entrada, como vista derivada, o resultado é igual por construção. Nada é organizado duas vezes.
- Isso só vale se as posições organizadas não voltarem para `chosen.document` nem para `memory.positions`. `autoLayout` não está provado idempotente: `visitOrder` ordena pela posição atual (model/auto-layout.ts:126-133), e nenhum título de teste em model/auto-layout.spec.ts cobre rodar duas vezes.
- Excluir uma parte com a prévia pronta, hoje: `chosen` é recalculado com as posições lembradas da proposta inteira (description/use-preview-materialization.ts), o bloco excluído deixa um buraco na coluna e a câmera não se move. Ao incluir de novo, o id conta como recém-chegado e a câmera pode saltar até ele (use-preview-canvas.ts:120-137). Ao excluir tudo, a prévia vira `undefined` e há `fitView` no nível.
- Entre rodadas, `inheritIdentities` com partes vazias devolve em `removed` todos os blocos anteriores (description/model/inherit-identities.ts, função `inheritIdentities`; use-preview-materialization.ts:51-54). O painel mostra `removed` fora do bloco `hasProposal` (description/proposal-panel.tsx:142 e :195-197). Pela leitura, durante o vazio aparece "Saíram da proposta: ..." com todos os blocos.
- Aplicar depende de `hasProposal`: a revisão só aparece com `!question && flow.hasProposal` (proposal-panel.tsx:198) e o botão fica bloqueado sem `ready` (proposal-panel.tsx:91-92). Um desenho retido só no canvas não permite aplicar a proposta velha.
- Decisão registrada em contrário: E14 rejeitou "reorganizar no fim" (plans/backend/GH-275-relatorio-de-decisoes.md:788), e a decisão 152 manteve a prévia em coluna e organização só ao aplicar (:1212-1214).
- Raias: `LanesLayer` desenha `editor.lanes` (process-canvas.tsx:197). Na raiz, `arrangeLevel` pode mudar a largura delas (model/auto-layout.ts:285-290), e uma raia pode ser criada sem bloco nenhum (structure-commands.ts:167). Não conferi na tela se "Descrever processo" é oferecido com raias e sem blocos.

## Opções

- Item 1, A: organizar como vista derivada, no memo do canvas, com a mesma `describedLevel` do aplicar, só com a proposta final (sem pergunta pendente), e enquadrar quando a geração termina Ganha: A prévia final fica igual ao que o aplicar grava. A ligação deixa de passar por trás de "Fim". O desenho do usuário não se move, porque `describedLevel` só organiza nível vazio. Não depende de idempotência. Perde: Os blocos mudam de lugar uma vez no fim, o que revê E14 e a decisão 152. Excluir um bloco rearranja os demais. Um teste existente precisa mudar.
- Item 1, B: só enquadrar o desenho no fim, sem organizar Ganha: Mantém E14 e 152. Mudança só na câmera. Perde: A ligação da recusa continua atrás de "Fim", e o desenho em coluna fica pequeno no enquadramento.
- Item 1, C: gravar a organização na materialização (`chosen.document` e `memory.positions`) Ganha: Um só documento para a prévia e o aplicar. Perde: O aplicar organizaria o já organizado, com idempotência não provada. As posições vazariam para a rodada seguinte e para a herança de identidades.
- Item 1, D: organizar também nas rodadas com pergunta Ganha: Toda rodada pronta fica legível. Perde: A rodada seguinte volta à coluna, porque as posições herdadas são as da coluna. São dois saltos por rodada.
- Item 2, A: reter só o desenho do canvas em estado próprio até a primeira parte nova Ganha: Sem canvas vazio. Não toca `hasProposal`, então nada velho pode ser aplicado. Invalidação num ponto só (`forget`). Perde: Na primeira parte nova o desenho ainda recomeça, com um bloco em coluna.
- Item 2, B: desenhar a partir de `memory.previous` ou manter as partes antigas em `useSuggestion` Ganha: Sem estado novo de canvas. Perde: `memory.previous` nunca é limpo e guarda o documento inteiro da época, o que esconderia edições. Manter partes antigas faria `hasProposal` verdadeiro, com risco de aplicar a proposta velha.

## Desenho recomendado

Item 1 opção A e item 2 opção A. Como revê E14 e a decisão 152, o mantenedor precisa saber e a troca precisa entrar no relatório de decisões antes do código. Caminhos a partir de processos/.

1. description/canvas-preview.ts
```ts
export interface CanvasPreview {
  readonly graph: ProcessGraph;
  readonly lanes: readonly Lane[];
  readonly proposedIds: ReadonlySet<string>;
  readonly complete: boolean;
}
export interface CanvasPreviewParams {
  readonly current: EditorDocument;
  readonly proposed: ProcessDocument;
  readonly levelPath: ProcessPath;
  readonly proposedIds: readonly string[];
  readonly complete: boolean;
  readonly arranged: boolean;
}
```
Lógica de `canvasPreviewOf`:

- Devolve `null` nas mesmas condições de hoje (nível inexistente ou `proposedIds` vazio).
- `const change = { current, proposed }`.
- `const drawn = arranged ? describedLevel(levelPath)(change) : editorDocumentOf(change)`.
- `graph = toProcessGraph(graphAt({ root: drawn.graph, path: levelPath }))`; `lanes = drawn.lanes`.
- `describedLevel` já decide se o nível estava vazio, então a regra fica num lugar só.

2. Novo description/use-preview-drawing.ts (tira a lógica do fluxo, que já tem 254 linhas)
```ts
export function usePreviewDrawing(params: {
  current: EditorDocument;
  chosen: Materialization;
  levelPath: ProcessPath;
  visible: boolean;
  complete: boolean;
  arranged: boolean;
  working: boolean;
}): { canvas: CanvasPreview | null; carryOver: () => void; drop: () => void };
```

- `drawing = useMemo(() => visible ? canvasPreviewOf(...) : null, [visible, current, chosen, levelPath, complete, arranged])`.
- `const [carried, setCarried] = useState<CanvasPreview | null>(null)`.
- `if (drawing !== null && carried !== null) setCarried(null)`: a primeira parte nova encerra a retenção, e ela não volta se depois tudo for excluído.
- `canvas = drawing ?? (working ? carried : null)`.
- `carryOver = () => setCarried(canvas)`; `drop = () => setCarried(null)`.

3. description/use-description-flow.ts

- Chamar o hook depois de `rounds`, com `visible: hasProposal`, `complete: phase === 'ready'` e `arranged: phase === 'ready' && rounds.question === undefined`. A proposta parada pelo usuário também é `ready` e sem pergunta, igual ao que o aplicar faz.
- `forget()` chama `drawing.drop()`. Isso cobre cancelar, descartar e obsoleto.
- `ask()`: chamar `drawing.carryOver()` logo depois de `forget()`. O closure ainda tem o `canvas` da tela, e o último `setState` do lote vence.
- Em `failed` ou `expired`, `working` é falso e o desenho retido some junto do aviso.
- A referência retida é o mesmo objeto, então o efeito do painel e a câmera não disparam durante a espera.

4. description/use-preview-canvas.ts, `usePreviewCamera`

- Acrescentar `const wasComplete = useRef(false)`.
- `const settled = shown?.complete === true && !(wasComplete.current && sameIds(known, shown.proposedIds))`; depois `wasComplete.current = shown?.complete === true`.
- `if (settled || ended) { if (!moved.current && !tooSmall(...)) void fitView(WHOLE_DRAWING_VIEW); return; }`, antes da lógica de `arrived`.
- Enquadra ao terminar a geração, inclusive em rodada com pergunta (em coluna), e de novo quando excluir ou incluir muda os blocos. Escolher responsável não move a câmera. Se a pessoa mexeu na câmera, nada se move, como hoje.

5. process-canvas.tsx:197: `lanes={preview?.lanes ?? editor.lanes}`.

6. Atualizar o comentário WHY de description/described-level.ts:6-10, porque a prévia final passa a usar a mesma função.

Achado ligado ao item 2, fora do que foi pedido, a decidir por quem orquestra: mostrar "Saíram da proposta" só com `finished && removed.length > 0` (description/proposal-panel.tsx:195). Hoje a lista aparece cheia durante o vazio e vai encolhendo.

Observabilidade: é mudança só de desenho no navegador, e não propus sinal novo. O plano deve dizer isso.

## Arquivos

- apps/frontend/backoffice/src/app/(painel)/processos/description/canvas-preview.ts
- apps/frontend/backoffice/src/app/(painel)/processos/description/use-preview-drawing.ts (novo)
- apps/frontend/backoffice/src/app/(painel)/processos/description/use-description-flow.ts
- apps/frontend/backoffice/src/app/(painel)/processos/description/use-preview-canvas.ts
- apps/frontend/backoffice/src/app/(painel)/processos/description/described-level.ts (só o comentário)
- apps/frontend/backoffice/src/app/(painel)/processos/process-canvas.tsx
- apps/frontend/backoffice/src/app/(painel)/processos/description/use-preview-camera.spec.ts
- apps/frontend/backoffice/src/app/(painel)/processos/description/description-arrival.spec.tsx
- apps/frontend/backoffice-e2e/src/process-description.spec.ts
- plans/backend/GH-275-relatorio-de-decisoes.md (revisão de E14 e da decisão 152, por quem orquestra)
- apps/frontend/backoffice/src/app/(painel)/processos/description/proposal-panel.tsx (opcional, só se o achado de "Saíram da proposta" entrar)

## Testes que falham antes

- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-arrival.spec.tsx`: organiza a prévia pronta no mesmo lugar em que o aplicar a deixa. Depois de `previewReady()`, guardar `drawn(screen).map(n => n.place)`, aplicar e esperar os blocos sem a marca de proposta: `expect(drawn(screen).map(n => n.place)).toEqual(shown)`. Hoje falha: a prévia está em x=0 e o aplicado em x=COLUMN_GAP (model/auto-layout.ts:335).
- `apps/frontend/backoffice/src/app/(painel)/processos/description/description-arrival.spec.tsx`: mantém o desenho anterior até a primeira parte da rodada seguinte, sem oferecer o aplicar. Primeira rodada com os 4 blocos e uma parte de pergunta; responder. Antes de qualquer parte nova: `expect(drawn(screen)).toHaveLength(4)` e `expect(body().queryByRole('button', { name: APPLY })).toBeNull()`. Depois de um `addStep` em 's-2' e da revelação: `toHaveLength(1)`. Hoje falha na primeira asserção, com 0 blocos. O id 's-2' da segunda sugestão no fake não foi conferido.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/use-preview-camera.spec.ts`: enquadra o desenho inteiro quando a geração termina. `follow({ ...previewAt(100), complete: false })`, depois `rerender` com `complete: true`: `expect(fitView).toHaveBeenCalledExactlyOnceWith(WHOLE_DRAWING_VIEW)`. Hoje `fitView` não é chamado.
- `apps/frontend/backoffice/src/app/(painel)/processos/description/use-preview-camera.spec.ts`: enquadra de novo quando os blocos da proposta pronta mudam, e não quando só os dados mudam. Com a prévia `complete` já enquadrada e `fitView.mockClear()`: `rerender` com o mesmo `proposedIds` em objeto novo mantém `not.toHaveBeenCalled()`; `rerender` com um id a menos dá `toHaveBeenCalledOnce()`. Hoje falha na segunda.
- `apps/frontend/backoffice-e2e/src/process-description.spec.ts`: D-01: responde as lacunas, vê a proposta crescer, aplica, desfaz de uma vez e não publica sem responsável. Antes de `applyButton(page).click()` (linha 99): esperar `D01_BLOCKS` nós e, para cada um, `await expect(nodes(page).nth(i)).toBeInViewport()`. Hoje os primeiros blocos ficam fora da vista.

## Riscos

- Teste existente a mudar, com motivo: "cresce um bloco por vez, e cada um fica onde nasceu" (description/description-arrival.spec.tsx:186-199). `watched()` chama `finish` antes da revelação (:115-125), então os quadros finais passam a estar organizados. A garantia vale durante a chegada: o teste deve observar sem `finish`, e a organização final ganha teste próprio. A quebra foi deduzida, não rodada.
- Mudança de decisão registrada (E14 e 152). O argumento da época foi que bloco que pula contraria o pedido do mantenedor. O desenho proposto move os blocos uma única vez, depois de a chegada acabar.
- Na primeira parte da rodada seguinte o desenho volta a um bloco em coluna. Isso é inerente a "manter até a primeira parte nova".
- Se a pessoa usar "Parar" antes da primeira parte nova, o desenho retido some, porque a rodada nova não tem nada a aplicar.
- Se a rodada nova trouxer só perguntas, o canvas fica vazio ao terminar, como hoje.
- O `moved` da câmera vale até o canvas ser remontado: quem moveu uma vez não é reenquadrado nas rodadas seguintes. É o comportamento atual.
- Os outros testes que constroem `CanvasPreview` precisam dos campos novos. Pela busca, só use-preview-camera.spec.ts:28-34.
- "com movimento reduzido a câmera vai ao bloco sem animação" (description-arrival.spec.tsx:255) deve continuar passando, porque o primeiro movimento é o `setCenter` durante a chegada. Não rodado.
- Os testes de partida de description-arrival, description-screen e description-changes podem ser afetados pelo enquadramento ou pela organização. Só li parte deles.

## Não conferido

- Nenhum teste, lint, typecheck, build ou e2e foi rodado. Os testes que falham antes da correção foram deduzidos por leitura.
- Nada foi visto na tela: câmera nos dois últimos blocos, intervalo de cerca de 7 s e ligação atrás de "Fim".
- Tempo de execução do `fitView` em relação aos nós novos. No pacote instalado, ele entra em fila (`fitViewQueued` e `nodeQueue`), mas o comportamento em execução não foi conferido.
- Estabilidade de cada dependência de `useActivityChoices`.
- Se "Descrever processo" é oferecido num nível com raias e sem blocos.
- Fora da regra do pedido, só em leitura: usei `sed`, `ls`, `wc` e `find` além de `rg`/`cat`; li o @xyflow/react em node_modules (checkout principal, fora da worktree) com `rg`, `ls` e um `grep` pelo ctx_execute; tentei um `node -e` de resolução de módulo, que falhou. Nada foi escrito.
- Partes B e C do pedido não foram analisadas.
