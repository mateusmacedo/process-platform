import type { StepInstance } from '@/shared/process/step-instance';

import type { StepDetails } from './viewer/step-details';

/** O que se lê de uma etapa em curso: na execução, a ativação; na simulação, a ficha aberta. */
export interface OpenInstance {
  readonly step: string;
  readonly repetition?: StepInstance;
}

function instancesByStep(
  open: readonly OpenInstance[],
): ReadonlyMap<string, readonly StepInstance[]> {
  const byStep = new Map<string, StepInstance[]>();
  for (const { step, repetition } of open) {
    if (repetition !== undefined) {
      const instances = byStep.get(step) ?? [];
      instances.push(repetition);
      byStep.set(step, instances);
    }
  }
  return byStep;
}

export interface WithInstancesParams {
  readonly details: ReadonlyMap<string, StepDetails>;
  readonly open: readonly OpenInstance[];
}

/** Os detalhes das etapas com as instâncias abertas de cada etapa que se repete. */
export function withInstances({
  details,
  open,
}: WithInstancesParams): ReadonlyMap<string, StepDetails> {
  const completed = new Map(details);
  for (const [stepRef, instances] of instancesByStep(open)) {
    const step = details.get(stepRef);
    if (step !== undefined) {
      completed.set(stepRef, { ...step, instances });
    }
  }
  return completed;
}
