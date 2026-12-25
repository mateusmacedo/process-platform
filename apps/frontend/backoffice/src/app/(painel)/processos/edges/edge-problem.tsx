import { cilWarning } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import type { ReactNode } from 'react';

export interface EdgeProblemTagProps {
  /** O texto da etiqueta, que começa por "Problema". */
  readonly children: ReactNode;
}

/** Etiqueta da conexão que quebra uma regra: o ícone e o texto, para a cor e a espessura não serem os únicos sinais. */
export function EdgeProblemTag({ children }: Readonly<EdgeProblemTagProps>) {
  return (
    <span className="process-edge-problem">
      <CIcon
        icon={cilWarning}
        aria-hidden="true"
        className="process-edge-problem__icon"
      />
      <span>{children}</span>
    </span>
  );
}

/** A conexão com problema numa legenda: a linha contínua e mais grossa, a etiqueta e o que ela quer dizer. */
export function ProblemFlowLegend() {
  return (
    <>
      <svg
        className="process-flow-symbol"
        viewBox="0 0 32 16"
        aria-hidden="true"
      >
        <path
          className="process-flow-symbol__line process-flow-symbol__line--problem"
          d="M 0 8 H 32"
        />
      </svg>
      <EdgeProblemTag>Problema</EdgeProblemTag>
      <span>conexão que quebra uma regra; a etiqueta diz qual</span>
    </>
  );
}
