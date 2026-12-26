import { useId } from 'react';

import type { StepInstance } from '@/shared/process/step-instance';
import {
  byInstanceNumber,
  stepInstanceText,
} from '@/shared/process/step-instance-text';
import type { StepProgress } from '@/shared/process/step-marks';

export interface RunStepInstancesProps {
  /** As instâncias abertas da etapa que se repete, uma por ativação. */
  readonly instances: readonly StepInstance[];
  /** As instâncias que já terminaram e o total; sem ele, a lista fica sem as contagens. */
  readonly progress?: StepProgress;
}

interface CountsTextParams {
  readonly open: number;
  readonly progress: StepProgress;
}

/** As contagens em uma linha: "2 abertas, 1 encerrada, 3 no total". */
function countsText({ open, progress }: CountsTextParams): string {
  const { done, total } = progress;
  const openWord = open === 1 ? 'aberta' : 'abertas';
  const doneWord = done === 1 ? 'encerrada' : 'encerradas';
  return `${open} ${openWord}, ${done} ${doneWord}, ${total} no total`;
}

/** As instâncias da etapa que se repete em curso, na ordem dos números, com as contagens dela. */
export function RunStepInstances({
  instances,
  progress,
}: Readonly<RunStepInstancesProps>) {
  const titleId = useId();
  if (instances.length === 0) {
    return null;
  }
  return (
    <section aria-labelledby={titleId} className="mb-2">
      <h4 id={titleId} className="process-run-panel__title">
        Instâncias em curso
      </h4>
      {progress === undefined ? null : (
        <p className="small text-body-secondary mb-1">
          {countsText({ open: instances.length, progress })}
        </p>
      )}
      <ul className="list-unstyled small mb-0">
        {byInstanceNumber(instances).map((instance) => (
          <li key={instance.number}>{stepInstanceText(instance)}</li>
        ))}
      </ul>
    </section>
  );
}
