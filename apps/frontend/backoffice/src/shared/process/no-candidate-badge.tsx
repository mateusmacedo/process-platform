import type { TaskCandidate } from '@/shared/api/task-candidates-contract';

export interface NoCandidateBadgeProps {
  readonly candidates: readonly TaskCandidate[];
}

/**
 * O aviso da tarefa sem nenhum candidato.
 *
 * WHY: ninguém a assume até alguém indicar uma pessoa, e só quem distribui as tarefas a vê.
 */
export function NoCandidateBadge({
  candidates,
}: Readonly<NoCandidateBadgeProps>) {
  return candidates.length === 0 ? (
    <span className="badge text-bg-warning ms-2">Indique quem a faz</span>
  ) : null;
}
