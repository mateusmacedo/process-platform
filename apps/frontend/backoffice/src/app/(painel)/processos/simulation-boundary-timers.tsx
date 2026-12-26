import { CButton } from '@coreui/react';
import { useId } from 'react';
import type {
  OpenStep,
  SimulationAnswer,
} from '@/shared/api/process-simulation-contract';
import { reachText } from '@/shared/process/boundary-text';

import { clockText } from './simulation-boundary-text';

export interface BoundaryTimersProps {
  readonly open: OpenStep;
  readonly busy: boolean;
  readonly onAct: (answer: SimulationAnswer) => void;
}

/**
 * Os eventos de borda de tempo da etapa aberta, com quando cada um vence e o botão que o faz vencer.
 *
 * WHY: a simulação não tem relógio; quem simula diz qual tempo acabou, e cada evento vence pelo id dele, porque a etapa
 * pode ter mais de um, além do prazo dela.
 */
export function BoundaryTimers({
  open,
  busy,
  onAct,
}: Readonly<BoundaryTimersProps>) {
  const id = useId();
  if (open.boundaryTimers.length === 0) {
    return null;
  }
  return (
    <ul
      className="list-unstyled small d-grid gap-1 mb-0"
      aria-label="Tempos dos eventos de borda"
    >
      {open.boundaryTimers.map((timer) => {
        const textId = `${id}-${timer.id}`;
        return (
          <li
            key={timer.id}
            className="d-flex flex-column align-items-start gap-1"
          >
            <span id={textId}>
              {`${timer.name}: vence ${clockText(timer)}; ${reachText(timer.interrupting)}.`}
            </span>
            <CButton
              size="sm"
              color="warning"
              variant="outline"
              type="button"
              aria-describedby={textId}
              disabled={busy}
              onClick={() =>
                onAct({
                  type: 'deadline',
                  step: open.step,
                  token: open.token,
                  exception: timer.id,
                })
              }
            >
              {`Vencer o tempo: ${timer.name}`}
            </CButton>
          </li>
        );
      })}
    </ul>
  );
}
