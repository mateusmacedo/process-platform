import { keepItemResult } from './collections';
import type { RunRecord } from './records';
import { keepInstanceAnswer } from './repetition-answers';
import { type DecidedDataParams, keepDecidedData } from './step-data';

/**
 * Guarda o que a decisão deixou: na posição da instância da etapa que se repete, na do item do "para cada" ou direto
 * nos dados da etapa.
 */
export function keepDecision(decision: DecidedDataParams): RunRecord {
  const { world, run, task, asked } = decision;
  if (task.repetition !== undefined) {
    return keepInstanceAnswer(decision);
  }
  if (task.item !== undefined) {
    return keepItemResult({ world, run, task, values: asked.values });
  }
  return keepDecidedData(decision);
}
