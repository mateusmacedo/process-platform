import {
  Background,
  Controls,
  type FinalConnectionState,
  MiniMap,
  ReactFlow,
  useReactFlow,
} from '@xyflow/react';
import { type DragEvent, useMemo } from 'react';

import { ariaLabels } from './aria-labels';
import { BLOCK_DRAG_TYPE } from './block-palette';
import type { PickerRequest } from './block-picker';
import { CanvasActionsProvider } from './canvas-actions';
import { ProcessConnectionLine } from './connection-line';
import type { CanvasPreview } from './description/canvas-preview';
import {
  usePreviewCamera,
  usePreviewNodes,
} from './description/use-preview-canvas';
import { EdgeDisplayProvider } from './edges/edge-display-context';
import { edgeTypes } from './edges/process-edge';
import { ReconnectingEdgeProvider } from './edges/reconnecting-edge-context';
import { IssuesProvider } from './issues-context';
import { LanesLayer } from './lanes-layer';
import type { Point } from './model/blocks';
import { isDataObject } from './model/data-links';
import { exceptionLinks } from './model/exceptions';
import { GRID_STEP } from './model/geometry';
import { isLibraryChoice } from './model/library-blocks';
import { ExceptionLinksProvider } from './nodes/exception-links-context';
import { nodeTypes } from './nodes/node-types';
import {
  blockOrigin,
  displayEdges,
  displayNodes,
  edgeDisplays,
  issuesByElement,
  taskAtPoint,
} from './process-graph';
import { useAnchoredConnections } from './use-anchored-connections';
import type { ProcessEditorState } from './use-process-editor';
import {
  WHOLE_DRAWING_MIN_ZOOM,
  WHOLE_DRAWING_VIEW,
} from './whole-drawing-view';

const SNAP_GRID: [number, number] = [GRID_STEP, GRID_STEP];

function pointerOf(event: MouseEvent | TouchEvent): Point | null {
  if ('changedTouches' in event) {
    const touch = event.changedTouches[0];
    return touch ? { x: touch.clientX, y: touch.clientY } : null;
  }
  return { x: event.clientX, y: event.clientY };
}

function handleDragOver(event: DragEvent<HTMLDivElement>) {
  if (!event.dataTransfer.types.includes(BLOCK_DRAG_TYPE)) {
    return;
  }
  event.preventDefault();
  event.dataTransfer.dropEffect = 'copy';
}

export interface ProcessCanvasProps {
  readonly editor: ProcessEditorState;
  readonly onRequestPick: (request: PickerRequest) => void;
  /** A proposta da descrição, desenhada no lugar do nível aberto, sem edição. */
  readonly preview?: CanvasPreview;
}

/**
 * O canvas do React Flow ligado ao estado do editor: drop dos blocos da biblioteca, ligação solta numa área vazia
 * (abre a biblioteca filtrada), as pontas presas onde a pessoa as solta na borda e as raias ao fundo, só no processo
 * principal.
 *
 * WHY: a assinatura posicional de `handleConnectEnd` é a que o React Flow chama no `onConnectEnd`.
 *
 * NOTE: a ligação que sai de um objeto de dados e cai numa área vazia não abre a biblioteca, porque ele só se liga ao
 * que já está no desenho.
 *
 * NOTE: "Ajustar à tela" fica só na barra do editor, sem botão repetido para o leitor de tela.
 */
export function ProcessCanvas({
  editor,
  onRequestPick,
  preview,
}: Readonly<ProcessCanvasProps>) {
  const { screenToFlowPosition } = useReactFlow();
  const connections = useAnchoredConnections(editor);
  const { issues, declarations } = editor;
  const graph = preview?.graph ?? editor.graph;
  const camera = usePreviewCamera(preview);
  const issuesById = useMemo(() => issuesByElement(issues), [issues]);
  const displays = useMemo(() => edgeDisplays(graph), [graph]);
  const nodes = useMemo(
    () => displayNodes(graph.nodes, declarations),
    [graph.nodes, declarations],
  );
  const { previewNodes, onPreviewChange } = usePreviewNodes({ preview, nodes });
  const links = useMemo(() => exceptionLinks(graph.nodes), [graph.nodes]);
  const edges = useMemo(
    () => displayEdges({ graph, issuesById }),
    [graph, issuesById],
  );
  const actions = useMemo(
    () => ({
      openSubprocess: editor.openSubprocess,
      requestInsertOnEdge: (edgeId: string) =>
        onRequestPick({ purpose: 'edge', edgeId }),
      explainConnection: editor.explainConnection,
    }),
    [editor.openSubprocess, editor.explainConnection, onRequestPick],
  );

  function handleDrop(event: DragEvent<HTMLDivElement>) {
    const kind = event.dataTransfer.getData(BLOCK_DRAG_TYPE);
    if (!isLibraryChoice(kind)) {
      return;
    }
    event.preventDefault();
    const point = screenToFlowPosition({ x: event.clientX, y: event.clientY });
    const task =
      kind === 'exception' ? taskAtPoint({ graph, point }) : undefined;
    if (task) {
      editor.dropException({ taskId: task.id, point });
      return;
    }
    editor.addBlock({ kind, position: blockOrigin(point) });
  }

  function handleConnectEnd(
    event: MouseEvent | TouchEvent,
    state: FinalConnectionState,
  ) {
    const pointer = pointerOf(event);
    const droppedOnPane = !state.isValid && state.toNode === null;
    if (!droppedOnPane) {
      editor.reportRefusal(state);
      return;
    }
    if (!state.fromNode || !state.fromHandle || !pointer) {
      return;
    }
    if (state.fromHandle.type !== 'source' || isDataObject(state.fromNode)) {
      return;
    }
    onRequestPick({
      purpose: 'output',
      source: state.fromNode.id,
      sourceHandle: state.fromHandle.id ?? null,
      position: blockOrigin(screenToFlowPosition(pointer)),
    });
  }

  return (
    <CanvasActionsProvider value={actions}>
      <IssuesProvider value={issuesById}>
        <EdgeDisplayProvider value={displays}>
          <ExceptionLinksProvider value={links}>
            <ReconnectingEdgeProvider value={connections.reconnecting}>
              <ReactFlow
                aria-label="Canvas do processo"
                nodes={previewNodes ?? nodes}
                edges={edges}
                nodeTypes={nodeTypes}
                edgeTypes={edgeTypes}
                onNodesChange={
                  previewNodes ? onPreviewChange : editor.onNodesChange
                }
                onMoveStart={camera.markMoved}
                onPointerDownCapture={camera.takeOverOnMinimap}
                onWheelCapture={camera.takeOverOnMinimap}
                onEdgesChange={editor.onEdgesChange}
                onNodeDragStart={editor.onDragStart}
                onNodeDragStop={editor.onDragStop}
                onSelectionDragStart={editor.onDragStart}
                onSelectionDragStop={editor.onDragStop}
                onConnect={connections.onConnect}
                onConnectEnd={handleConnectEnd}
                isValidConnection={editor.isValidConnection}
                onReconnectStart={connections.onReconnectStart}
                onReconnect={connections.onReconnect}
                onReconnectEnd={connections.onReconnectEnd}
                connectionLineComponent={ProcessConnectionLine}
                deleteKeyCode={null}
                snapToGrid
                snapGrid={SNAP_GRID}
                minZoom={WHOLE_DRAWING_MIN_ZOOM}
                fitView
                fitViewOptions={WHOLE_DRAWING_VIEW}
                ariaLabelConfig={ariaLabels}
                onDragOver={handleDragOver}
                onDrop={handleDrop}
              >
                {editor.path.length === 0 ? (
                  <LanesLayer
                    lanes={preview?.lanes ?? editor.lanes}
                    onResizeLane={preview ? undefined : editor.resizeLane}
                  />
                ) : null}
                <Background gap={SNAP_GRID[0]} />
                <Controls
                  showFitView={false}
                  showInteractive={false}
                  onZoomIn={camera.takeOver}
                  onZoomOut={camera.takeOver}
                />
                <MiniMap pannable zoomable />
              </ReactFlow>
            </ReconnectingEdgeProvider>
          </ExceptionLinksProvider>
        </EdgeDisplayProvider>
      </IssuesProvider>
    </CanvasActionsProvider>
  );
}
