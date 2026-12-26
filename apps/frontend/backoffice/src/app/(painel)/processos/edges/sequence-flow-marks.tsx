import { BaseEdge, type EdgeProps } from '@xyflow/react';
import { useId } from 'react';

import type { ProcessEdge, SequenceFlowMark } from '../process-graph';

/** Lado, em pixels do canvas, do quadrado em que o sinal é desenhado; a linha passa pelo meio dele. */
const MARK_SIZE = 16;

/** A barra cruza a linha logo depois do começo; o losango vazio parte do começo dela. */
const MARK_PATH: Readonly<Record<SequenceFlowMark, string>> = {
  default: 'M 6 3 L 12 13',
  conditional: 'M 1 8 L 8 4 L 15 8 L 8 12 Z',
};

interface MarkShapeProps {
  readonly mark: SequenceFlowMark;
}

function MarkShape({ mark }: Readonly<MarkShapeProps>) {
  return (
    <path
      className={`process-flow-mark process-flow-mark--${mark}`}
      d={MARK_PATH[mark]}
    />
  );
}

export interface SequenceFlowLineProps
  extends Pick<EdgeProps<ProcessEdge>, 'id' | 'markerEnd' | 'style'> {
  readonly path: string;
  /** Sem sinal, a linha começa lisa. */
  readonly mark: SequenceFlowMark | undefined;
}

/**
 * A linha de uma conexão, com o sinal do BPMN no começo dela.
 *
 * WHY: o marcador tem id próprio porque o editor e a simulação aberta sobre ele desenham as mesmas conexões na mesma
 * página, e fica no grupo da conexão para o estilo dele acompanhar o estado dela.
 */
export function SequenceFlowLine({
  id,
  path,
  markerEnd,
  style,
  mark,
}: Readonly<SequenceFlowLineProps>) {
  const markerId = useId();
  return (
    <>
      <BaseEdge
        id={id}
        path={path}
        markerStart={mark ? `url('#${markerId}')` : undefined}
        markerEnd={markerEnd}
        style={style}
      />
      {mark ? (
        <defs>
          <marker
            id={markerId}
            viewBox={`0 0 ${MARK_SIZE} ${MARK_SIZE}`}
            markerWidth={MARK_SIZE}
            markerHeight={MARK_SIZE}
            markerUnits="userSpaceOnUse"
            refX={0}
            refY={MARK_SIZE / 2}
            orient="auto"
          >
            <MarkShape mark={mark} />
          </marker>
        </defs>
      ) : null}
    </>
  );
}

/** O caminho padrão numa legenda: a linha com a barra, o nome e o que ele quer dizer. */
export function DefaultFlowLegend() {
  return (
    <>
      <svg
        className="process-flow-symbol"
        viewBox="0 0 32 16"
        aria-hidden="true"
      >
        <path className="process-flow-symbol__line" d="M 0 8 H 32" />
        <MarkShape mark="default" />
      </svg>
      <strong>Caminho padrão</strong>
      <span>conexão que segue quando nenhuma condição é atendida</span>
    </>
  );
}

/** A ligação de dados numa legenda: a linha pontilhada, o nome e o que ela quer dizer. */
export function DataLinkLegend() {
  return (
    <>
      <svg
        className="process-flow-symbol"
        viewBox="0 0 32 16"
        aria-hidden="true"
      >
        <path
          className="process-flow-symbol__line process-flow-symbol__line--data"
          d="M 2 8 H 32"
        />
      </svg>
      <strong>Dados</strong>
      <span>quem lê ou grava o objeto; a execução não passa por ela</span>
    </>
  );
}
