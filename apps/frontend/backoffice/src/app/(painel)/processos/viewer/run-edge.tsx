import { cilCheckAlt } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { EdgeLabelRenderer, type EdgeProps } from '@xyflow/react';

import { useEdgeDisplay } from '../edges/edge-display-context';
import { SequenceFlowLine } from '../edges/sequence-flow-marks';
import { useEdgeLine } from '../edges/use-edge-line';
import type { ProcessEdge } from '../process-graph';
import { FOCUSED_EDGE_LAYER, RUN_EDGE_TYPE } from './run-graph';
import { TAKEN_TEXT } from './run-marks';
import { useEdgeTaken } from './run-marks-context';

/**
 * Conexão do diagrama da execução: em degraus, sempre em linha contínua, com seta, com a barra do caminho padrão e com
 * cada ponta no lugar em que foi presa, como no editor, mas sem o botão de inserir bloco. O rótulo mostra o significado
 * da transição, o nome, a marca de caminho percorrido, quando a execução já passou por ela, e a etiqueta "Sai" ou
 * "Chega" (`label`), quando ela toca o bloco selecionado.
 *
 * WHY: a etiqueta não vai ao leitor de tela porque o nome da conexão já diz o sentido por extenso.
 */
export function RunEdgeView(props: EdgeProps<ProcessEdge>) {
  const { id, label: focusTag, markerEnd, style } = props;
  const display = useEdgeDisplay(id);
  const taken = useEdgeTaken(id);
  const line = useEdgeLine(props);
  const showMeaning = display.meaning !== 'next';
  const hasLabel =
    showMeaning || display.text !== '' || taken || Boolean(focusTag);

  return (
    <>
      <SequenceFlowLine
        id={id}
        path={line.path}
        markerEnd={markerEnd}
        style={style}
        mark={display.mark}
      />
      {hasLabel ? (
        <EdgeLabelRenderer>
          <div
            className="process-edge-label process-run-edge-label"
            style={{
              transform: `translate(-50%, -50%) translate(${line.label.x}px, ${line.label.y}px)`,
              zIndex: focusTag ? line.layer + FOCUSED_EDGE_LAYER : line.layer,
            }}
          >
            {taken ? (
              <span className="process-run-edge-label__taken">
                <CIcon icon={cilCheckAlt} aria-hidden="true" />
                <span className="visually-hidden">{TAKEN_TEXT}</span>
              </span>
            ) : null}
            {focusTag ? <strong aria-hidden="true">{focusTag}</strong> : null}
            {showMeaning ? (
              <span className="process-edge-label__meaning">
                {display.meaningText}
              </span>
            ) : null}
            {display.text ? (
              <span className="process-edge-label__text">{display.text}</span>
            ) : null}
          </div>
        </EdgeLabelRenderer>
      ) : null}
    </>
  );
}

// NOTE: fora de componente, pelo mesmo motivo dos tipos de bloco.
export const runEdgeTypes = { [RUN_EDGE_TYPE]: RunEdgeView };
