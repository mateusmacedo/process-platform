import { useId } from 'react';

import {
  type ActivityWait,
  activityWaitText,
} from '@/shared/process/activity-text';

export interface RunStepActivitiesProps {
  /** As atividades automáticas em execução na etapa. */
  readonly waits: readonly ActivityWait[];
}

/** A atividade automática que a etapa executa agora: ela termina sozinha, sem botão para a pessoa. */
export function RunStepActivities({ waits }: Readonly<RunStepActivitiesProps>) {
  const titleId = useId();
  if (waits.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Atividade
      </h4>
      <ul className="list-unstyled small mb-0">
        {waits.map((wait) => (
          <li key={`${wait.activationId}|${wait.title}`}>
            {activityWaitText(wait)}
          </li>
        ))}
      </ul>
    </section>
  );
}
