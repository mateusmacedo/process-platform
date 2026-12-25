import {
  ReactFlow,
  type ReactFlowProps,
  ReactFlowProvider,
} from '@xyflow/react';

import { type CanvasActions, CanvasActionsProvider } from '../canvas-actions';
import { EdgeDisplayProvider } from '../edges/edge-display-context';
import { IssuesProvider } from '../issues-context';
import { ExceptionLinksProvider } from '../nodes/exception-links-context';
import type { ProcessEdge, ProcessNode } from '../process-graph';
import { runEdgeTypes } from '../viewer/run-edge';
import { NO_ISSUES } from '../viewer/run-graph';
import { RunMarksProvider } from '../viewer/run-marks-context';
import { runNodeTypes } from '../viewer/run-node-types';
import { viewerAriaLabels } from '../viewer/viewer-aria-labels';
import type { PrintLevel } from './print-levels';

/** No papel nenhum comando do canvas age. */
const NO_ACTIONS: CanvasActions = {
  openSubprocess: () => undefined,
  requestInsertOnEdge: () => undefined,
  explainConnection: () => null,
};

/** Menor zoom aceito: a prévia de uma folha grande, na menor escala, fica bem abaixo do mínimo do React Flow. */
const MIN_ZOOM = 0.01;

type FlowProps = Pick<
  ReactFlowProps<ProcessNode, ProcessEdge>,
  | 'nodes'
  | 'edges'
  | 'defaultNodes'
  | 'defaultEdges'
  | 'defaultViewport'
  | 'onNodesChange'
  | 'children'
>;

export interface PrintFlowProps extends FlowProps {
  /**
   * Único na página inteira. WHY: a seta de cada ligação é achada pelo id do diagrama; com o id repetido ela sairia do
   * canvas da tela, que some na impressão, e a ligação ficaria sem seta no papel.
   */
  readonly id: string;
  readonly level: PrintLevel;
}

/**
 * Uma cópia parada do diagrama, com os blocos e as ligações do diagrama da execução: sem o botão de inserir, sem marca
 * de problema e sem nada que se arraste ou se selecione.
 *
 * WHY: o provedor próprio separa a cópia do canvas aberto na tela; sem ele, as duas dividiriam os mesmos blocos.
 */
export function PrintFlow({ id, level, ...flow }: Readonly<PrintFlowProps>) {
  return (
    <CanvasActionsProvider value={NO_ACTIONS}>
      <IssuesProvider value={NO_ISSUES}>
        <EdgeDisplayProvider value={level.displays}>
          <RunMarksProvider value={level.marks}>
            <ExceptionLinksProvider value={level.links}>
              <ReactFlowProvider>
                <ReactFlow
                  {...flow}
                  id={id}
                  aria-label={`Desenho de ${level.name}`}
                  nodeTypes={runNodeTypes}
                  edgeTypes={runEdgeTypes}
                  minZoom={MIN_ZOOM}
                  nodesDraggable={false}
                  nodesConnectable={false}
                  nodesFocusable={false}
                  edgesFocusable={false}
                  edgesReconnectable={false}
                  elementsSelectable={false}
                  panOnDrag={false}
                  zoomOnScroll={false}
                  zoomOnPinch={false}
                  zoomOnDoubleClick={false}
                  preventScrolling={false}
                  deleteKeyCode={null}
                  disableKeyboardA11y
                  ariaLabelConfig={viewerAriaLabels}
                />
              </ReactFlowProvider>
            </ExceptionLinksProvider>
          </RunMarksProvider>
        </EdgeDisplayProvider>
      </IssuesProvider>
    </CanvasActionsProvider>
  );
}
