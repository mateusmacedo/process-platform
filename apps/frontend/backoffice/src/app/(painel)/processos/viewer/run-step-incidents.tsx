import { useId } from 'react';

import {
  type IncidentWait,
  IncidentWaitFacts,
} from '@/shared/process/incident-wait';
import { StepInstanceLine } from '@/shared/process/step-instance-line';

export interface RunStepIncidentsProps {
  /** As esperas por intervenção em curso na etapa. */
  readonly waits: readonly IncidentWait[];
}

/** A intervenção que a etapa espera: a causa, quando lida, e o caminho para a tela que a resolve. */
export function RunStepIncidents({ waits }: Readonly<RunStepIncidentsProps>) {
  const titleId = useId();
  if (waits.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Intervenção
      </h4>
      <ul className="list-unstyled d-grid gap-2 small mb-0">
        {waits.map((wait) => (
          <li key={wait.activation.incidentId ?? wait.activation.activationId}>
            <StepInstanceLine instance={wait.activation.repetition} />
            <IncidentWaitFacts wait={wait} className="mb-0" />
          </li>
        ))}
      </ul>
    </section>
  );
}
