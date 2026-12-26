import type { StepCandidate } from './blocks';
import { placedRules } from './step-candidates';

/** Diz se há candidato que só se conhece quando a tarefa abre, que a repetição por candidato não aceita. */
export function hasComputedCandidate(
  candidates: readonly StepCandidate[] = [],
): boolean {
  return placedRules(candidates).length > 0;
}

/** Diz se algum candidato é mais de uma pessoa: papel, grupo, cargo ou unidade. */
export function hasSharedCandidate(
  candidates: readonly StepCandidate[] = [],
): boolean {
  return candidates.some(
    ({ kind }) => kind !== 'person' && kind !== 'card-assignee',
  );
}
