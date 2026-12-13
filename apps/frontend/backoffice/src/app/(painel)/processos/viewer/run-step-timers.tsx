import { useId } from 'react';

import { ProcessMoment } from '@/shared/process/process-moment';

export interface RunStepTimersProps {
  /** Os vencimentos (ISO 8601) dos temporizadores em curso na etapa. */
  readonly dueAts: readonly string[];
}

/** O vencimento do temporizador em curso na etapa, para a pessoa saber quando a execução segue sozinha. */
export function RunStepTimers({ dueAts }: Readonly<RunStepTimersProps>) {
  const titleId = useId();
  if (dueAts.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Temporizador
      </h4>
      <ul className="list-unstyled small mb-0">
        {dueAts.map((at) => (
          <li key={at}>
            Vence em <ProcessMoment at={at} />
          </li>
        ))}
      </ul>
    </section>
  );
}
