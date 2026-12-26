import type { JsonObject, ProgressRecord, RunRecord } from './records';
import type { InstanceRecord } from './repetition-records';

export interface InstanceHolder {
  readonly repetition?: InstanceRecord;
}

/**
 * A instância no formato do `RunRepetitionResponse` do `run` e do `TaskRepetitionResponse` do `task`.
 *
 * NOTE: o serviço só põe a chave na etapa que se repete, e o item só tem valor na origem por lista.
 */
export function repetitionView({ repetition }: InstanceHolder): JsonObject {
  if (repetition === undefined) {
    return {};
  }
  return { repetition: { ...repetition, item: repetition.item ?? null } };
}

/** O andamento de cada repetição em curso, pelo endereço da etapa: as instâncias que terminaram e o total. */
export function repetitionProgress(
  run: RunRecord,
): Readonly<Record<string, ProgressRecord>> {
  const progress: Record<string, ProgressRecord> = {};
  for (const [step, repetition] of Object.entries(run.repetitions ?? {})) {
    const done = repetition.completed + repetition.terminated;
    progress[step] = { done, total: repetition.total };
  }
  return progress;
}
