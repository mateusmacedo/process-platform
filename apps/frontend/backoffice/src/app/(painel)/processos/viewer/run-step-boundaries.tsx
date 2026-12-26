import { useId } from 'react';

import type { RunBoundary } from '@/shared/api/run-boundaries-contract';
import {
  occurrenceText,
  reachText,
  remainingText,
  triggerCause,
} from '@/shared/process/boundary-text';
import { ProcessMoment } from '@/shared/process/process-moment';

/** O que dispara o evento e o que ele faz, "Dispara pelo tempo; a atividade continua." */
function boundaryText({ trigger, interrupting }: RunBoundary): string {
  const cause = trigger === undefined ? null : triggerCause(trigger);
  const reach = reachText(interrupting);
  return cause === null
    ? `Se disparar, ${reach}.`
    : `Dispara ${cause}; ${reach}.`;
}

/** A ocorrência que o relógio espera e quantas faltam, "ocorrência 2 de 5, faltam 3 depois desta". */
function cycleText({ occurrence, occurrences }: RunBoundary): string {
  const params = { occurrence, total: occurrences };
  return [occurrenceText(params), remainingText(params)]
    .filter((part) => part !== null)
    .join(', ');
}

interface BoundaryClockProps {
  readonly boundary: RunBoundary;
}

function BoundaryClock({ boundary }: Readonly<BoundaryClockProps>) {
  if (boundary.dueAt === undefined) {
    return null;
  }
  const cycle = cycleText(boundary);
  return (
    <span className="d-block">
      Vence em <ProcessMoment at={boundary.dueAt} />
      {cycle === '' ? null : ` (${cycle})`}
    </span>
  );
}

export interface RunStepBoundariesProps {
  /** Os eventos de borda da etapa que ainda podem disparar. */
  readonly boundaries: readonly RunBoundary[];
}

/** Os eventos de borda armados na etapa em curso: o nome, o que os dispara, se interrompem e quando o tempo vence. */
export function RunStepBoundaries({
  boundaries,
}: Readonly<RunStepBoundariesProps>) {
  const titleId = useId();
  if (boundaries.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Eventos de borda ativos
      </h4>
      <ul className="list-unstyled d-grid gap-2 small mb-0">
        {boundaries.map((boundary) => (
          <li key={boundary.id}>
            <strong>{boundary.name || 'Evento de borda sem nome'}</strong>
            <span className="d-block text-body-secondary">
              {boundaryText(boundary)}
            </span>
            <BoundaryClock boundary={boundary} />
          </li>
        ))}
      </ul>
    </section>
  );
}
