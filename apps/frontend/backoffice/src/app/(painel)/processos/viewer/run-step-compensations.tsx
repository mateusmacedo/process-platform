import { useId } from 'react';

import type { StepCompensation } from './step-details';

export interface RunStepCompensationsProps {
  /** As compensações em curso que desfazem a etapa. */
  readonly compensations: readonly StepCompensation[];
}

/** A compensação em curso que desfaz esta etapa concluída, porque o processo foi cancelado. */
export function RunStepCompensations({
  compensations,
}: Readonly<RunStepCompensationsProps>) {
  const titleId = useId();
  if (compensations.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Compensação
      </h4>
      <ul className="list-unstyled small mb-0">
        {compensations.map((compensation) => (
          <li key={compensation.activationId}>
            Desfazendo esta etapa: a tarefa "{compensation.name}" está em curso.
          </li>
        ))}
      </ul>
    </section>
  );
}
