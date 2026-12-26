import { cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { EdgeLabelRenderer, type EdgeProps } from '@xyflow/react';

import { useCanvasActions } from '../canvas-actions';
import type { ProcessEdge } from '../process-graph';
import { useEdgeDisplay } from './edge-display-context';
import { EdgeProblemTag } from './edge-problem';
import { SequenceFlowLine } from './sequence-flow-marks';
import { useEdgeLine } from './use-edge-line';
import { useReconnectGrips } from './use-reconnect-grips';

interface EdgeLabelClassNameParams {
  readonly selected: boolean | undefined;
  readonly hasProblem: boolean;
}

function edgeLabelClassName(params: EdgeLabelClassNameParams): string {
  const classes = ['process-edge-label', 'nodrag', 'nopan'];
  if (params.selected) {
    classes.push('process-edge-label--selected');
  }
  if (params.hasProblem) {
    classes.push('process-edge-label--problem');
  }
  return classes.join(' ');
}

/**
 * Conexão em degraus, sempre em linha contínua, com seta e, no caminho padrão, a barra no começo. Cada ponta toca o bloco
 * no lugar em que foi presa ou, sem lugar escolhido, no ponto de ligação. O rótulo mostra o nome (ramo, desfecho ou o
 * digitado) e o significado da transição; o "+" no meio divide a conexão e insere um bloco nela, menos na ligação de
 * dados, que não se divide. A que quebra uma regra leva ao lado a etiqueta com o problema (`label`).
 *
 * WHY: a etiqueta não vai ao leitor de tela porque o nome da conexão já traz o mesmo texto.
 */
export function ProcessEdgeView(props: EdgeProps<ProcessEdge>) {
  const { id, label: problem, markerEnd, style, selected } = props;
  const { requestInsertOnEdge } = useCanvasActions();
  const display = useEdgeDisplay(id);
  const line = useEdgeLine(props);
  const lineRef = useReconnectGrips(line);
  const showMeaning = display.meaning !== 'next';

  return (
    <>
      <g ref={lineRef}>
        <SequenceFlowLine
          id={id}
          path={line.path}
          markerEnd={markerEnd}
          style={style}
          mark={display.mark}
        />
      </g>
      <EdgeLabelRenderer>
        <div
          className={edgeLabelClassName({
            selected,
            hasProblem: Boolean(problem),
          })}
          style={{
            transform: `translate(-50%, -50%) translate(${line.label.x}px, ${line.label.y}px)`,
            zIndex: line.layer,
          }}
        >
          {showMeaning ? (
            <span className="process-edge-label__meaning">
              {display.meaningText}
            </span>
          ) : null}
          {display.text ? (
            <span className="process-edge-label__text">{display.text}</span>
          ) : null}
          {display.data === undefined ? (
            <button
              type="button"
              className="process-edge-label__insert"
              aria-label={`Inserir bloco na ${display.description}`}
              onClick={() => requestInsertOnEdge(id)}
            >
              <CIcon icon={cilPlus} aria-hidden="true" />
            </button>
          ) : null}
          {problem ? (
            <span className="process-edge-label__problem" aria-hidden="true">
              <EdgeProblemTag>{problem}</EdgeProblemTag>
            </span>
          ) : null}
        </div>
      </EdgeLabelRenderer>
    </>
  );
}

// NOTE: fora de componente, pelo mesmo motivo dos `nodeTypes`.
export const edgeTypes = { process: ProcessEdgeView };
