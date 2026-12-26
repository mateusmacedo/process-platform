import {
  Background,
  Controls,
  MiniMap,
  type OnNodesChange,
  ReactFlow,
  useReactFlow,
} from '@xyflow/react';
import { useEffect, useMemo } from 'react';

import { type CanvasActions, CanvasActionsProvider } from '../canvas-actions';
import { useDeclarations } from '../declarations-context';
import { EdgeDisplayProvider } from '../edges/edge-display-context';
import { IssuesProvider } from '../issues-context';
import { type LaneResize, LanesLayer } from '../lanes-layer';
import type { Lane } from '../model/document';
import { exceptionLinks } from '../model/exceptions';
import { GRID_STEP } from '../model/geometry';
import { ExceptionLinksProvider } from '../nodes/exception-links-context';
import {
  edgeDisplays,
  type ProcessGraph,
  type ProcessNode,
} from '../process-graph';
import {
  WHOLE_DRAWING_MIN_ZOOM,
  WHOLE_DRAWING_VIEW,
} from '../whole-drawing-view';
import { runEdgeTypes } from './run-edge';
import { NO_ISSUES, runEdges, runNodes } from './run-graph';
import { type LevelMarks, RunMarksProvider } from './run-marks-context';
import { runNodeTypes } from './run-node-types';
import { viewerAriaLabels } from './viewer-aria-labels';

/** Tempo, em milissegundos, do deslocamento até o bloco pedido: curto, só para a pessoa ver para onde a tela foi. */
const FOCUS_DURATION = 300;

/** Pedido para enquadrar o diagrama: um bloco ou, sem ele, o nível inteiro. */
export interface FocusRequest {
  readonly nodeId?: string;
  /** Muda a cada pedido, para o mesmo bloco poder ser pedido de novo. */
  readonly tick: number;
}

interface RunFocusProps {
  readonly request: FocusRequest | null;
}

/** Leva a tela ao bloco pedido de fora do diagrama, como pelo painel; o clique no próprio bloco não desloca nada. */
function RunFocus({ request }: Readonly<RunFocusProps>) {
  const { fitView } = useReactFlow();
  useEffect(() => {
    if (request === null) {
      return;
    }
    const nodes = request.nodeId ? [{ id: request.nodeId }] : undefined;
    void fitView({ ...WHOLE_DRAWING_VIEW, nodes, duration: FOCUS_DURATION });
  }, [request, fitView]);
  return null;
}

export interface RunCanvasProps {
  /** Blocos e conexões do nível mostrado, como estão no desenho da versão. */
  readonly level: ProcessGraph;
  /** Os blocos do nível como a pessoa os arrumou nesta tela: com a posição e a seleção dela. */
  readonly nodes: readonly ProcessNode[];
  /** Raias ao fundo; vazio dentro de um subprocesso. */
  readonly lanes: readonly Lane[];
  readonly marks: LevelMarks;
  /** Bloco selecionado, cujas conexões se destacam. */
  readonly selectedId: string | null;
  readonly focus: FocusRequest | null;
  readonly onNodesChange: OnNodesChange<ProcessNode>;
  /** Pedido de nova largura para uma raia, que também só vale nesta tela. */
  readonly onResizeLane: (change: LaneResize) => void;
  readonly onOpenSubprocess: (nodeId: string) => void;
}

/**
 * Um nível do processo no React Flow: os blocos do editor com as marcas da execução. Dá para selecionar um bloco,
 * arrastá-lo e mudar a largura das raias para ler melhor, sem ligar, remover nem mudar o desenho da versão. Dos
 * comandos do editor, só "abrir subprocesso" age.
 *
 * NOTE: os blocos do editor pedem os comandos de `actions`; no diagrama da execução não há conexão para inserir bloco
 * nem ligação para explicar.
 *
 * WHY: arrastar no diagrama da execução é só arrumar a tela (`selectNodesOnDrag` desligado); quem abre os detalhes é o
 * clique ou o Enter no bloco.
 */
export function RunCanvas({
  level,
  nodes: arranged,
  lanes,
  marks,
  selectedId,
  focus,
  onNodesChange,
  onResizeLane,
  onOpenSubprocess,
}: Readonly<RunCanvasProps>) {
  const declarations = useDeclarations();
  const displays = useMemo(() => edgeDisplays(level), [level]);
  const links = useMemo(() => exceptionLinks(arranged), [arranged]);
  const nodes = useMemo(
    () => runNodes({ nodes: arranged, marks: marks.nodes, declarations }),
    [arranged, marks.nodes, declarations],
  );
  const edges = useMemo(
    () =>
      runEdges({
        graph: level,
        takenEdges: marks.takenEdges,
        focusId: selectedId,
      }),
    [level, marks.takenEdges, selectedId],
  );
  const actions = useMemo<CanvasActions>(
    () => ({
      openSubprocess: onOpenSubprocess,
      requestInsertOnEdge: () => undefined,
      explainConnection: () => null,
    }),
    [onOpenSubprocess],
  );

  return (
    <CanvasActionsProvider value={actions}>
      <IssuesProvider value={NO_ISSUES}>
        <EdgeDisplayProvider value={displays}>
          <RunMarksProvider value={marks}>
            <ExceptionLinksProvider value={links}>
              <ReactFlow
                aria-label="Diagrama da execução"
                nodes={nodes}
                edges={edges}
                nodeTypes={runNodeTypes}
                edgeTypes={runEdgeTypes}
                onNodesChange={onNodesChange}
                selectNodesOnDrag={false}
                nodesConnectable={false}
                edgesReconnectable={false}
                deleteKeyCode={null}
                minZoom={WHOLE_DRAWING_MIN_ZOOM}
                fitView
                fitViewOptions={WHOLE_DRAWING_VIEW}
                ariaLabelConfig={viewerAriaLabels}
              >
                <LanesLayer lanes={lanes} onResizeLane={onResizeLane} />
                <Background gap={GRID_STEP} />
                <Controls
                  showInteractive={false}
                  fitViewOptions={WHOLE_DRAWING_VIEW}
                />
                <MiniMap pannable zoomable />
                <RunFocus request={focus} />
              </ReactFlow>
            </ExceptionLinksProvider>
          </RunMarksProvider>
        </EdgeDisplayProvider>
      </IssuesProvider>
    </CanvasActionsProvider>
  );
}
