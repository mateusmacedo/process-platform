import type { StepProgress } from '@/shared/process/step-marks';
import {
  isCount,
  isPositiveInteger,
  isRecord,
} from '@/shared/process/stored-values';

function toStepProgress(value: unknown): StepProgress | null {
  if (!isRecord(value)) {
    return null;
  }
  const { done, total } = value;
  return isCount(done) && isPositiveInteger(total) ? { done, total } : null;
}

/**
 * Lê o andamento dos Laços e dos "para cada" (`progress`), como a simulação do `process` e o `stepStates` do `run` o
 * devolvem: pelo endereço do bloco, as passagens contadas e o máximo, ou os itens concluídos e o total. O campo ausente
 * (a execução gravada antes dele) fica vazio, e o bloco fora do formato fica de fora, sem derrubar o resto: o andamento
 * é só informativo.
 */
export function toProgress(value: unknown): ReadonlyMap<string, StepProgress> {
  const progress = new Map<string, StepProgress>();
  if (!isRecord(value)) {
    return progress;
  }
  for (const [stepRef, stored] of Object.entries(value)) {
    const read = toStepProgress(stored);
    if (stepRef.trim() !== '' && read !== null) {
      progress.set(stepRef, read);
    }
  }
  return progress;
}
