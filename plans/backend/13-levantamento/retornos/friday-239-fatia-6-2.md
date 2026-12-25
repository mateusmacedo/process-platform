# Retorno da fatia 6.2 (#239): conexão em qualquer ponto da borda do bloco

Situação: FINAL (a rodada da esteira de 25/12 está no fim do arquivo)

**Atualização de 25/12:** o patch da seção 8 já foi aplicado pela sessão. O parágrafo seguinte é o da primeira entrega.

**Falta um passo de quem orquestra: aplicar o patch da seção 8.** Sem ele, os campos de lado e posição existem e têm teste, mas **não aparecem no editor**, porque o comando que eles chamam mora em arquivos fora da minha lista. O arraste não depende do patch. Pedi a inclusão desses arquivos por mensagem, não recebi resposta e não os toquei.

Nada foi executado: nenhum teste, lint, typecheck, build, formatação nem e2e. Tudo foi conferido por leitura. O patch passou no `git apply --check`, que só diz que ele se aplica.

Siglas: FE = `apps/frontend/backoffice/src/app/(painel)/processos`; E2E = `apps/frontend/backoffice-e2e/src`; RF = o fonte do `@xyflow/react` 13.0.2 e do `@xyflow/system` 1.0.0, lido do sourcemap do pacote instalado.

## 1. O que foi feito

1. **Documento.** `data.anchors = { source: { side, at }, target: { side, at } }`, cada ponta opcional. A ponta ilegível volta ao ponto de ligação e entra na contagem de ajustes que a tela já avisa. Os dados da conexão saem sempre na mesma ordem, porque o editor compara o texto do rascunho para dizer se há alteração a salvar.
2. **Cálculo.** Do lado e da posição ao ponto da borda, e o inverso, para cartão, pílula, círculo e losango.
3. **Desenho.** As duas linhas usam o mesmo cálculo (`edges/use-edge-line.ts`). A conexão sem âncora recebe os mesmos números de antes. Seta, barra do caminho padrão e etiquetas da 19.1 não mudaram.
4. **Arraste.** Durante o arraste, uma faixa invisível de 12px para cada lado da borda aceita a ponta. A linha arrastada gruda no lugar em que a ponta vai ficar. Ligar e prender são um passo só do desfazer.
5. **Alça.** A alça de cada ponta acompanha o lugar em que a linha toca o bloco. Sem isso, a ponta presa na lateral só poderia ser pega no ponto de ligação antigo.
6. **Propriedades.** "Lado da saída", "Posição da saída (%)" e os dois da chegada (dependem do patch).
7. **Arrumação, cópia, desfazer.** `auto-layout.ts` e `clipboard.ts` já copiam os dados da conexão: ganharam só teste. `editing.ts` mudou só no `reconnectEdge`, que passa a aceitar os dados junto da conexão, e ficou com 314 linhas (eram 315).

## 2. Arquivos

**backoffice, alterados:** FE/`model/blocks.ts`, `model/draft.ts`, `model/editing.ts`, `edges/process-edge.tsx`, `viewer/run-edge.tsx`, `connection-line.tsx`, `nodes/block-node.tsx`, `process-canvas.tsx`, `properties/edge-properties.tsx`; specs `connection-line.spec.tsx`, `edges/process-edge.spec.tsx`, `viewer/run-edge.spec.tsx`, `model/auto-layout.spec.ts`, `model/clipboard.spec.ts`, `model/editing.spec.ts`.

**backoffice, criados, com nome na lista:** FE/`model/edge-anchors.ts`, `edges/anchor-point.ts` e os specs `model/edge-anchors.spec.ts`, `edges/anchor-point.spec.ts`, `process-canvas.spec.tsx`, `properties/edge-properties.spec.tsx`.

**backoffice, criados, sem nome na lista** (código novo em arquivo próprio, pelo limite de tamanho; confira se concorda):

| Arquivo                                | Papel                                                         |
| -------------------------------------- | ------------------------------------------------------------- |
| `model/anchored-edges.ts` (e spec)     | troca a âncora nos dados da conexão                           |
| `edges/anchored-ends.ts` (e spec)      | liga o cálculo puro ao bloco medido pelo React Flow           |
| `edges/use-edge-line.ts`               | o traço comum às duas linhas                                  |
| `edges/use-reconnect-grips.ts`         | o lugar das alças                                             |
| `edges/reconnecting-edge-context.tsx`  | qual conexão está mudando de ponta                            |
| `edges/drawn-block-test-kit.ts`        | bloco medido, para os testes                                  |
| `nodes/border-zones.tsx` (e spec)      | as faixas da borda                                            |
| `use-anchored-connections.ts` (e spec) | ligar e religar com o lugar                                   |
| `properties/edge-anchor-fields.tsx`    | os campos de lado e posição                                   |
| `model/draft-anchors.spec.ts`          | ida e volta do rascunho (o `draft.spec.ts` já tem 373 linhas) |

**backoffice-e2e:** `process-edge-anchors.spec.ts` (criado) e `support/flow-geometry.ts` (só acréscimo).

**process-document, criado:** `packages/process-document/src/test/java/dev/processplatform/process/document/EdgeAnchorsDocumentTest.java`.

**process-core, criado:** `apps/backend/process/core/src/test/java/dev/processplatform/process/core/domain/model/EdgeAnchorsHashTest.java`.

## 3. Prova dos três requisitos

| Requisito | O que a tela mostra                                                                                                                      | Código                                                                                         | Teste                                                                                                          |
| --------- | ---------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------------- | -------------------------------------------------------------------------------------------------------------- |
| 01:01-710 | a ponta prende em qualquer lugar dos quatro lados, chegando ou saindo, e volta igual ao reabrir e na execução                            | FE/`nodes/border-zones.tsx:116`, `use-anchored-connections.ts:32`, `edges/use-edge-line.ts:38` | E2E/`process-edge-anchors.spec.ts:180`; FE/`edges/process-edge.spec.tsx:211`, `viewer/run-edge.spec.tsx:194`   |
| 12:12-009 | no desvio, a ponta prende fora do meio dos lados, e a saída continua sendo do mesmo ramo; a borda tocada é a do **cartão** (decisão 4.1) | FE/`edges/anchor-point.ts:92`, `nodes/border-zones.tsx:102`                                    | E2E/`process-edge-anchors.spec.ts:256`; FE/`edges/anchor-point.spec.ts:133`, `nodes/border-zones.spec.tsx:139` |
| 01:01-712 | **parcial**: o fluxo vai da esquerda para a direita; de cima para baixo já ia. A orientação do fluxo de mensagem fica para a 6.10        | os mesmos do 01:01-710                                                                         | E2E/`process-edge-anchors.spec.ts:180`                                                                         |

- Pelas propriedades (parte do critério de aceite): FE/`properties/edge-anchor-fields.tsx:175`; E2E `:328`. **Este teste do e2e falha enquanto o patch não entrar.**
- Rascunho e publicação no serviço: `EdgeAnchorsDocumentTest`, com ida e volta, inclusive no subprocesso.
- Hash: a prova é em duas metades. O núcleo não tem leitor de JSON, então não há como montar "dois documentos" ali. O `EdgeAnchorsDocumentTest` prova que o documento com e o sem âncora dão o **mesmo grafo**; o `EdgeAnchorsHashTest` fixa o texto canônico e o resumo desse grafo. O valor fixado foi calculado por mim com SHA-256 sobre o texto escrito à mão.
- Nenhum código de produção do serviço precisou mudar.

## 4. Decisões

**4.1 O que é a borda do desvio hoje. Precisa do mantenedor.** Hoje o desvio é um cartão retangular com o losango desenhado como símbolo dentro (`nodes/gateway-node.tsx:26`; parte 19, D09); a forma de losango só chega na 19.3. Opções: (a) tocar a borda do cartão: a seta fica visível, e a posição gravada não depende da forma. (b) Tocar o losango que caberia na caixa: a ponta cairia dentro do cartão, que cobre a linha, e a seta sumiria. (c) Tocar o símbolo de 32px: a linha passaria por cima do nome. Escolhida: (a). Por quê: `top` em 0,25 é o meio do lado superior esquerdo do losango nos dois contornos, na mesma vertical; quando a 19.3 trocar a forma, `outlineOf` passa a devolver `DIAMOND_OUTLINE` para os desvios, sem converter documento. **Consequência:** o cálculo do losango está escrito e testado, como o pedido manda, mas nenhum bloco o usa ainda.

**4.2 Como a borda aceita a ponta.** Opções: (a) quatro faixas que repetem o id do ponto de ligação, só durante o arraste. (b) O bloco inteiro aceita: soltar no meio também ligaria, o que hoje abre o seletor de blocos. (c) Pontos novos por âncora: mudaria os ids gravados. Escolhida: (a). Fonte: RF `xyhandle/XYHandle.ts:279` (o ponto sob o ponteiro tem prioridade) e `xyhandle/utils.ts:102` (vale o primeiro com o id, por isso as faixas vêm depois).

**4.3 Saída por ramo.** A borda não diz por qual ramo a conexão sai. Escolhida: em bloco com várias saídas, a borda só aceita a conexão que já é dele, e ela mantém o ramo; as outras ligam pelos pontos com nome. Alternativa: escolher o ramo mais próximo, que trocaria o ramo sem a pessoa pedir. Fonte: D22, "o ponto continua dizendo de que saída ela sai".

**4.4 Perto do ponto de ligação.** Soltar a até 8px dele não grava lugar: vale o ponto. Alternativa: gravar sempre, e toda conexão comum ganharia âncora. Consequência: esses 8px só se escolhem pelas propriedades.

**4.5 Como mover as alças.** O React Flow desenha a alça no ponto de ligação e não tem opção para mudá-la (RF `EdgeWrapper/EdgeUpdateAnchors.tsx`). Opções: (a) reposicionar a alça dele depois de cada desenho. (b) Alça própria: o React Flow não exporta o que inicia o arraste. Escolhida: (a). **Risco:** depende da classe `react-flow__edgeupdater-*`, a mesma que o e2e já usa; confira ao atualizar a biblioteca.

**4.6 Precisão.** A posição é gravada em centésimos, a mesma do campo em porcentagem. Em um bloco de 180px, o erro é de até 0,9px.

**4.7 Âncora inválida.** Opções: tirar e contar como ajuste, ou aproximar do valor válido. Escolhida: tirar e contar, a convenção escrita em `model/draft.ts`.

**4.8 Como o lugar chega ao comando.** `use-connection-commands.ts` não está na lista. O lugar vai em `data`, junto da conexão que o canvas já passa a ele, e o comando a copia inteira (`:86` e `:108`).

## 5. Testes que já existiam e mudaram

- `connection-line.spec.tsx`: só a preparação. A linha passou a ler o bloco medido, o ponteiro e o zoom, então o teste precisa do `ReactFlowProvider` e de blocos com tamanho. As asserções antigas são as mesmas.
- Os outros specs só ganharam casos.

## 6. O que não foi testado nem conferido

- Nada rodou (topo). O arraste real só tem prova no e2e: no jsdom, o `process-canvas.spec.tsx` troca o `ReactFlow` por um substituto.
- Não medi a faixa de 12px com o canvas muito afastado: em zoom 0,5 ela tem 6px na tela.
- Arraste por toque: o React Flow aceita ligar por toque, mas a alça de religar só responde ao mouse. Já era assim.
- Âncora em bloco girado ou redimensionado: não existe no editor.
- `ProcessCanvas` tem cerca de 115 linhas; já passava das 80 e cresceu 3.

## 7. Documentação a acrescentar

- `apps/frontend/backoffice/README.md`, linha 146 (tabela, "Conexões"), no fim: "Cada ponta pode ser presa em qualquer lugar da borda do bloco: solte-a ali ao ligar ou ao arrastar a alça da ponta, ou escolha o lado e a posição no painel. O lugar fica no rascunho e na versão, aparece igual no diagrama da execução e não muda o processo publicado. Solta no ponto de ligação, a ponta volta a ficar nele."
- `apps/frontend/backoffice-e2e/AGENTS.md`, depois da frase do `clickEdge`: "`endOfEdge` lê onde a linha começa ou termina, e `borderOnCanvas` e `borderOnScreen` dão um lugar da borda do bloco no canvas e na página, para conferir e para arrastar. Exemplo: `src/process-edge-anchors.spec.ts`."
- `plans/backend/13-requisitos/fluxos-de-sequencia.md`: 01:01-710 e 12:12-009 em "atendido" (o segundo, conforme a decisão 4.1) e 01:01-712 em "parcial".
- Fatia 19.3: trocar o contorno dos desvios em `outlineOf` (`edges/anchor-point.ts:49`).

## 8. Patch para os arquivos fora da lista

O que faz: (1) cria o comando `updateEdgeAnchor` no painel e no editor; (2) faz a divisão de uma conexão pelo "+" deixar cada trecho com a própria ponta. **Sem a parte 2 há um defeito:** ao inserir um bloco numa conexão com a chegada presa, esse lugar passa para o bloco novo, e o trecho até o destino antigo o perde.

Está também em `(scratchpad da sessão)/patch/fora-da-lista.patch`. Para aplicar pela raiz da worktree: `git apply <arquivo>`.

```diff
--- a/apps/frontend/backoffice/src/app/(painel)/processos/properties/panel-commands.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/properties/panel-commands.ts
@@ -11,6 +11,7 @@
   RenameLaneChange,
   ResizeLaneChange,
 } from '../structure-commands';
+import type { AnchorCommands } from './edge-anchor-fields';
 
 export interface UpdateBlockChange {
   readonly nodeId: string;
@@ -121,7 +122,8 @@
 
 /** O que o painel de propriedades pede ao editor; o estado do `useProcessEditor` já tem esse formato. */
 export interface PanelCommands
-  extends Pick<StepFieldCommands, 'updateStepField'> {
+  extends Pick<StepFieldCommands, 'updateStepField'>,
+    AnchorCommands {
   readonly updateBlock: (change: UpdateBlockChange) => void;
   readonly addBranch: (nodeId: string) => void;
   readonly renameBranch: (change: RenameBranchChange) => void;
--- a/apps/frontend/backoffice/src/app/(painel)/processos/properties/panel-commands-test-kit.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/properties/panel-commands-test-kit.ts
@@ -21,6 +21,7 @@
     removeMapping: vi.fn(),
     setActivityInput: vi.fn(),
     updateEdgeLabel: vi.fn(),
+    updateEdgeAnchor: vi.fn(),
     duplicateSelected: vi.fn(),
     deleteSelected: vi.fn(),
     convert: vi.fn(),
--- a/apps/frontend/backoffice/src/app/(painel)/processos/edit-commands.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/edit-commands.ts
@@ -1,3 +1,4 @@
+import { updateEdgeAnchor } from './model/anchored-edges';
 import { createBlock } from './model/block-factory';
 import type { BlockKind, Point } from './model/blocks';
 import {
@@ -19,6 +20,7 @@
   updateEdgeLabel,
 } from './model/editing';
 import type { ProcessEdge, ProcessGraph, ProcessNode } from './process-graph';
+import type { UpdateEdgeAnchorChange } from './properties/edge-anchor-fields';
 import type {
   RemoveBranchChange,
   RenameBranchChange,
@@ -113,6 +115,19 @@
     });
   }
 
+  function updateConnectionAnchor({
+    edgeId,
+    end,
+    anchor,
+    discrete,
+  }: Readonly<UpdateEdgeAnchorChange>) {
+    change({
+      update: (current) =>
+        updateEdgeAnchor({ graph: current, edgeId, end, anchor }),
+      key: discrete ? undefined : `edge:${edgeId}:anchor:${end}`,
+    });
+  }
+
   function deleteSelected() {
     change({ update: deleteSelection });
   }
@@ -148,6 +163,7 @@
     addBlock,
     updateBlock,
     updateEdgeLabel: updateConnectionLabel,
+    updateEdgeAnchor: updateConnectionAnchor,
     deleteSelected,
     duplicateSelected,
     clear,
--- a/apps/frontend/backoffice/src/app/(painel)/processos/properties/edge-properties.tsx
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/properties/edge-properties.tsx
@@ -8,7 +8,7 @@
 import type { ProcessIssue } from '../model/issues';
 import { findOutputPort, TRANSITION_TEXT } from '../model/ports';
 import type { ProcessEdge, ProcessGraph } from '../process-graph';
-import { type AnchorCommands, EdgeAnchorFields } from './edge-anchor-fields';
+import { EdgeAnchorFields } from './edge-anchor-fields';
 import { IssueList } from './issue-list';
 import type { PanelCommands } from './panel-commands';
 import { SelectionActions } from './selection-actions';
@@ -17,7 +17,7 @@
   readonly edge: ProcessEdge;
   readonly graph: ProcessGraph;
   readonly issues: readonly ProcessIssue[];
-  readonly commands: PanelCommands & Partial<AnchorCommands>;
+  readonly commands: PanelCommands;
 }
 
 /**
@@ -40,7 +40,6 @@
   const targetName = target ? blockName(target) : 'bloco removido';
   const isBranch =
     port?.meaning === 'condition' || port?.meaning === 'parallel';
-  const { updateEdgeAnchor } = commands;
 
   return (
     <>
@@ -73,14 +72,12 @@
           }
         />
       )}
-      {updateEdgeAnchor ? (
-        <EdgeAnchorFields
-          anchors={edge.data?.anchors}
-          onChange={(change) =>
-            updateEdgeAnchor({ edgeId: edge.id, ...change })
-          }
-        />
-      ) : null}
+      <EdgeAnchorFields
+        anchors={edge.data?.anchors}
+        onChange={(change) =>
+          commands.updateEdgeAnchor({ edgeId: edge.id, ...change })
+        }
+      />
       <CButton
         color="secondary"
         variant="outline"
--- a/apps/frontend/backoffice/src/app/(painel)/processos/use-process-editor.spec.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/use-process-editor.spec.ts
@@ -194,6 +194,35 @@
     expect(result.current.isValidConnection(busy)).toBe(false);
   });
 
+  it('prende a ponta de uma conexão: um passo por lado escolhido e um só para a digitação da posição', () => {
+    const { result } = setup();
+    const end = { edgeId: 'task-1-end', end: 'source' } as const;
+    const anchorOf = () => result.current.graph.edges[1]?.data?.anchors?.source;
+
+    act(() =>
+      result.current.updateEdgeAnchor({
+        ...end,
+        anchor: { side: 'right', at: 0.5 },
+        discrete: true,
+      }),
+    );
+    for (const at of [0.02, 0.25]) {
+      act(() =>
+        result.current.updateEdgeAnchor({
+          ...end,
+          anchor: { side: 'right', at },
+        }),
+      );
+    }
+    expect(anchorOf()).toEqual({ side: 'right', at: 0.25 });
+
+    act(() => result.current.undo());
+    expect(anchorOf()).toEqual({ side: 'right', at: 0.5 });
+
+    act(() => result.current.undo());
+    expect(anchorOf()).toBeUndefined();
+  });
+
   it('não grava seleção nem medida como passo', () => {
     const { result } = setup();
     selectNode({ result, id: 'task-1' });
--- a/apps/frontend/backoffice/src/app/(painel)/processos/model/anchored-edges.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/model/anchored-edges.ts
@@ -72,3 +72,23 @@
   }
   return found ? { nodes: graph.nodes, edges } : graph;
 }
+
+/** Os dados de cada trecho de uma conexão dividida por um bloco. */
+export interface SplitLinkData {
+  /** O trecho que sai da origem antiga. */
+  readonly incoming: LinkData | undefined;
+  /** O trecho que chega ao destino antigo. */
+  readonly outgoing: LinkData | undefined;
+}
+
+/** Cada trecho fica com a ponta dele; o rótulo segue com o que sai da origem. */
+export function splitLinkData(data: LinkData | undefined): SplitLinkData {
+  return {
+    incoming: linkDataWithAnchor({ data, end: 'target', anchor: undefined }),
+    outgoing: linkDataWithAnchor({
+      data: undefined,
+      end: 'target',
+      anchor: data?.anchors?.target,
+    }),
+  };
+}
--- a/apps/frontend/backoffice/src/app/(painel)/processos/model/composite.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/model/composite.ts
@@ -1,3 +1,4 @@
+import { splitLinkData } from './anchored-edges';
 import { kindOf, PAIRED_SPLIT } from './block-specs';
 import {
   type BlockKind,
@@ -62,7 +63,8 @@
 
 /**
  * Divide a conexão e põe o bloco no meio, num passo só. O trecho que sai da origem mantém o id, o ramo e o rótulo da
- * conexão original; o bloco sai pela primeira saída dele até o destino antigo.
+ * conexão original; o bloco sai pela primeira saída dele até o destino antigo. Cada trecho fica com a ponta que a pessoa
+ * prendeu na borda do bloco dele.
  */
 export function insertOnEdge<N extends GraphNode>(
   params: InsertOnEdgeParams<N>,
@@ -83,11 +85,13 @@
     }),
     selected: true,
   };
+  const data = splitLinkData(edge.data);
   const incoming: LabeledEdge = {
     ...edge,
     target: placed.id,
     targetHandle: INPUT_HANDLE,
     selected: false,
+    data: data.incoming,
   };
   const outgoing: LabeledEdge = {
     id: createId(),
@@ -95,6 +99,7 @@
     sourceHandle: firstOutput,
     target: edge.target,
     targetHandle: edge.targetHandle ?? INPUT_HANDLE,
+    data: data.outgoing,
   };
   const edges: LabeledEdge[] = [];
   for (const candidate of unselected(graph.edges)) {
--- a/apps/frontend/backoffice/src/app/(painel)/processos/model/composite.spec.ts
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/model/composite.spec.ts
@@ -66,6 +66,33 @@
     expect(step?.selected).toBe(true);
   });
 
+  it('deixa cada trecho com a ponta que estava presa no bloco dele', () => {
+    const source = { side: 'right', at: 0.5 } as const;
+    const target = { side: 'left', at: 0.25 } as const;
+    const anchored: Graph<GraphNode, LabeledEdge> = {
+      nodes: graph.nodes,
+      edges: [
+        {
+          ...link({ source: 'decision', target: 'end', sourceHandle: 'yes' }),
+          data: { label: 'aprovado', anchors: { source, target } },
+        },
+      ],
+    };
+
+    const result = insertOnEdge({
+      graph: anchored,
+      edgeId: 'decision-yes-end',
+      block: block({ id: 'step', type: 'task' }),
+      createId: sequentialIds(),
+    });
+
+    expect(result.edges[0]?.data).toEqual({
+      label: 'aprovado',
+      anchors: { source },
+    });
+    expect(result.edges[1]?.data).toEqual({ anchors: { target } });
+  });
+
   it('não insere bloco sem entrada ou sem saída', () => {
     const result = insertOnEdge({
       graph,
```

## 9. Validação, um comando por vez, depois do patch

Pela trava de validação e pelo `heavy-run`:

```bash
pnpm format
./gradlew --no-daemon --max-workers=2 :process-document:spotlessApply
./gradlew --no-daemon --max-workers=2 :process-core:spotlessApply
pnpm format:check
pnpm nx lint backoffice
pnpm nx lint backoffice-e2e
pnpm nx typecheck backoffice-e2e
./gradlew --no-daemon --max-workers=2 :process-document:test --tests '*EdgeAnchorsDocumentTest'
./gradlew --no-daemon --max-workers=2 :process-core:test --tests '*EdgeAnchorsHashTest'
```

O painel não tem alvo `typecheck`: os tipos dele se conferem com o `tsc` do projeto ou com o `next build` da esteira.

Vitest, os arquivos da fatia em FE: `model/edge-anchors.spec.ts`, `model/anchored-edges.spec.ts`, `model/draft-anchors.spec.ts`, `model/draft.spec.ts`, `model/editing.spec.ts`, `model/auto-layout.spec.ts`, `model/clipboard.spec.ts`, `model/composite.spec.ts`, `edges/anchor-point.spec.ts`, `edges/anchored-ends.spec.ts`, `edges/process-edge.spec.tsx`, `viewer/run-edge.spec.tsx`, `connection-line.spec.tsx`, `nodes/border-zones.spec.tsx`, `nodes/block-node.spec.tsx`, `use-anchored-connections.spec.ts`, `use-process-editor.spec.ts`, `process-canvas.spec.tsx`, `properties/edge-properties.spec.tsx`, `properties/properties-panel.spec.tsx`.

E2e, na esteira: `process-edge-anchors.spec.ts` e os que arrastam conexões: `process-editor-toolbar.spec.ts`, `process-editor-reference.spec.ts`, `process-diagram-lines.spec.ts`, `process-sequence-flows.spec.ts`, `process-print.spec.ts`.

## Rodada da esteira (25/12)

As duas falhas têm a mesma causa: **o mouse do teste mirou pontos fora da área visível do canvas**. O editor abre enquadrado só no primeiro bloco. Prender, selecionar e reabrir funcionam; quem mudou foi o teste. Nada foi executado: a causa sai da leitura do código e da conta.

### A causa, no código

1. No `@xyflow/react` 13.0.2, o enquadramento inicial é resolvido na **primeira** chamada de `updateNodeInternals` do store (`src/store/index.ts:202`), com os blocos já medidos naquele instante (`system/src/utils/graph.ts:345`).
2. O `BlockPorts` chama `updateNodeInternals(id)` ao montar, um bloco por vez (`nodes/block-node.tsx`, o `useEffect`). O gancho pede isso num `requestAnimationFrame` (`src/hooks/useUpdateNodeInternals.ts:66`), que roda antes da medida conjunta do `ResizeObserver`. Ele passa `triggerFitView: false`, mas o store não lê esse argumento (`store/index.ts:184`).
3. Resultado: o canvas abre com zoom 1,2 centrado no Início. O repositório já registrava o efeito: "nesta janela o Fim abre abaixo da área visível do canvas" (`process-editor.spec.ts:59`). A mesma conta põe o Fim do processo da base em y = 543 de um canvas de 485.

O `useEffect` é de 25/11/2026, anterior a esta fatia.

### As coordenadas

Canvas de cerca de 700 x 485 px na janela de 1600 x 1000. A largura e a altura são conta minha pelo CSS; a altura é compatível com o mínimo de `process-editor.spec.ts:358`.

| Ponto                                      | No desenho | Na tela, ao abrir   | Depois de "Ajustar à tela" |
| ------------------------------------------ | ---------- | ------------------- | -------------------------- |
| alça de chegada do desvio (falha 2)        | 734, 84    | **1123**, 193: fora | 442, 105                   |
| clique a 20% da conexão ancorada (falha 3) | 521, 75    | **867**, 183: fora  | 324, 100                   |
| esquerda de "Conferir pedido" (teste 1)    | 320, 133   | 626, 252: dentro    | 213, 132                   |

Por isso o teste 1 passou: tudo o que ele arrasta cabe na vista inicial.

### Falha 2, linha 266

- **O número.** O cartão da decisão mede 188,3125 px, e não 180. A ponta sem âncora termina no ponto de ligação: x = 188,3125/2 = 94,15625 e y = 1 (borda) − 3 (metade do ponto) = −2. O lugar pedido, medido com `offsetWidth` 188, é x = 47, y = 0. √(47,15625² + 2²) = **47,198643**; observado, 47,198644. Testei por força bruta todos os lados e posições, com larguras de 180 a 240 e alturas de 50 a 120: nenhuma ponta presa dá esse número.
- **O que aconteceu.** O arraste nem começou. Para alcançar a alça fora da vista, o `hover` do Playwright rola o `.react-flow`; o React Flow desfaz a rolagem em seguida (`container/ReactFlow/index.tsx:158`), e o `mouse.down` cai fora da alça.

### Falha 3, linha 330

O `clickEdge` clica na coordenada calculada, sem rolar nada. Em x = 867 de um canvas de 700, o clique cai sobre o painel de propriedades, à direita. Nada é selecionado, o painel segue com o resumo do processo, e o campo não existe. Pela conta, a conexão estava ancorada (sem âncora, o ponto a 20% seria outro, também fora da vista): o que faltou foi selecioná-la.

### O que mudou

Só `E2E/process-edge-anchors.spec.ts`:

- `frameDrawing`: usa "Ajustar à tela" e espera Início, Pagar e Fim caberem no canvas. Roda ao abrir e depois do `reload` do terceiro teste. É o que `process-editor.spec.ts:62` já faz.
- Teste novo: leva a ponta de **chegada** de um bloco comum ("Pagar") para outro lado.
- Nenhuma tolerância nem asserção mudou.

Enquadrados, os pontos dos quatro testes ficam a mais de 40 px da borda (onde o canvas rola sozinho) e fora do minimapa, em canvas de 660 x 460 a 740 x 540.

### Por analogia

- **Religar a chegada num bloco comum:** a mesma causa valeria para qualquer bloco fora da vista; coberto pelo teste novo.
- **Clicar numa conexão ancorada no diagrama da execução:** não se aplica. Lá a conexão não se seleciona, por desenho (`viewer/run-graph.ts:115`, `selectable: false`).
- **O diagrama da execução** usa o mesmo `BlockPorts`, então deve abrir com o mesmo enquadramento errado. O teste 1 passa porque só lê o traçado.

### Decisão que fica com você: corrigir a vista inicial

É um defeito real e anterior: quem abre um processo largo vê só o começo dele. Opções:

- **(a) Reportar e corrigir à parte.** Não mistura uma mudança de vista com esta fatia.
- **(b) Corrigir agora.** Muda a vista inicial em 37 arquivos de e2e que abrem o editor ou a execução. Alguns podem falhar, por exemplo por um bloco cair sob o minimapa, e não tenho como rodá-los.

Escolhida: **(a)**. O patch abaixo está pronto, passa no `git apply --check` e **não foi aplicado**. O primeiro teste dele falharia no código de hoje. O `frameDrawing` continua valendo com ou sem ele.

```diff
--- a/apps/frontend/backoffice/src/app/(painel)/processos/nodes/block-node.tsx
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/nodes/block-node.tsx
@@ -6,7 +6,7 @@
   Position,
   useUpdateNodeInternals,
 } from '@xyflow/react';
-import { useEffect } from 'react';
+import { useEffect, useRef } from 'react';
 
 import { useCanvasActions } from '../canvas-actions';
 import { useElementIssues } from '../issues-context';
@@ -63,6 +63,9 @@
  * única que ganha a saída "Prazo expirado" passa a mostrar as saídas com nome. Durante o arraste de uma conexão, a borda
  * inteira aceita a ponta.
  *
+ * WHY: na montagem quem mede é o próprio React Flow, todos os blocos juntos; avisar aqui, bloco a bloco, o faria
+ * enquadrar o canvas só com o primeiro medido.
+ *
  * NOTE: as faixas da borda vêm depois dos pontos porque repetem o id deles, e o React Flow usa o primeiro que acha.
  */
 export function BlockPorts({ id, node }: Readonly<BlockPortsProps>) {
@@ -74,8 +77,13 @@
   const isSingle =
     spec.output === 'single' && single !== undefined && ports.length === 1;
 
-  // biome-ignore lint/correctness/useExhaustiveDependencies: criar ou remover uma saída muda os pontos, e o React Flow só os remede quando avisado.
+  const measuredPorts = useRef(portIds);
+
   useEffect(() => {
+    if (measuredPorts.current === portIds) {
+      return;
+    }
+    measuredPorts.current = portIds;
     updateNodeInternals(id);
   }, [id, portIds, updateNodeInternals]);
 
--- /dev/null
+++ b/apps/frontend/backoffice/src/app/(painel)/processos/nodes/block-ports.spec.tsx
@@ -0,0 +1,46 @@
+import { render } from '@testing-library/react';
+import { ReactFlowProvider } from '@xyflow/react';
+
+import type { PortNode } from '../model/ports';
+import { decisionBranches } from '../model/test-graph';
+import { mockReactFlow } from '../react-flow-test-setup';
+import { BlockPorts } from './block-node';
+
+const updateNodeInternals = vi.fn();
+
+vi.mock('@xyflow/react', async (importOriginal) => ({
+  ...(await importOriginal<object>()),
+  useUpdateNodeInternals: () => updateNodeInternals,
+}));
+
+mockReactFlow();
+
+function decisionWith(branches: PortNode['data']['branches']): PortNode {
+  return { type: 'decision', data: { label: 'Aprovado?', branches } };
+}
+
+function ports(node: PortNode) {
+  return (
+    <ReactFlowProvider>
+      <BlockPorts id="high" node={node} />
+    </ReactFlowProvider>
+  );
+}
+
+describe('BlockPorts: aviso ao React Flow', () => {
+  beforeEach(() => updateNodeInternals.mockClear());
+
+  it('não avisa na montagem, para o enquadramento inicial contar com todos os blocos', () => {
+    render(ports(decisionWith(decisionBranches)));
+
+    expect(updateNodeInternals).not.toHaveBeenCalled();
+  });
+
+  it('avisa uma vez quando uma saída entra ou sai', () => {
+    const { rerender } = render(ports(decisionWith(decisionBranches)));
+
+    rerender(ports(decisionWith(decisionBranches.slice(0, 1))));
+
+    expect(updateNodeInternals).toHaveBeenCalledExactlyOnceWith('high');
+  });
+});
```

### O que a sessão deve rodar

Um por vez, pela trava: `pnpm format:check`, `pnpm nx lint backoffice-e2e` e `pnpm nx typecheck backoffice-e2e`.

Na esteira: `process-edge-anchors.spec.ts`, agora com quatro testes. Nenhum arquivo do painel nem dos serviços mudou nesta rodada.
