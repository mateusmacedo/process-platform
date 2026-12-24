import {
  ANY_MEMBER,
  MAX_TASK_CANDIDATES,
  type TaskCandidate,
} from '@/shared/api/task-candidates-contract';

import {
  candidateEntriesOf,
  missingCandidateText,
  type NamedCandidateKind,
} from './task-candidates-text';
import type { DirectoryEntry, WorkspaceDirectory } from './workspace-directory';

/**
 * A escolha na janela de reatribuir: qualquer membro, ou os candidatos marcados, que ficam guardados enquanto a pessoa
 * alterna entre os dois.
 */
export interface CandidatesDraft {
  readonly anyone: boolean;
  readonly chosen: readonly TaskCandidate[];
}

/** A escolha que começa pelos candidatos que a tarefa tem. */
export function draftOf(candidates: readonly TaskCandidate[]): CandidatesDraft {
  const anyone = candidates.some((candidate) => candidate.kind === 'anyone');
  return { anyone, chosen: anyone ? [] : candidates };
}

/** A escolha pronta para o pedido; `null` sem nenhum candidato ou acima do teto do `task`. */
export function chosenCandidates({
  anyone,
  chosen,
}: CandidatesDraft): readonly TaskCandidate[] | null {
  if (anyone) {
    return [ANY_MEMBER];
  }
  const accepted = chosen.length > 0 && chosen.length <= MAX_TASK_CANDIDATES;
  return accepted ? chosen : null;
}

export interface ChoiceParams {
  readonly chosen: readonly TaskCandidate[];
  readonly candidate: TaskCandidate;
}

export function isChosen({ chosen, candidate }: ChoiceParams): boolean {
  return chosen.some(
    ({ kind, id }) => kind === candidate.kind && id === candidate.id,
  );
}

/** A lista com o candidato marcado, ou sem ele quando já estava. */
export function withToggled({
  chosen,
  candidate,
}: ChoiceParams): readonly TaskCandidate[] {
  if (!isChosen({ chosen, candidate })) {
    return [...chosen, candidate];
  }
  return chosen.filter(
    ({ kind, id }) => kind !== candidate.kind || id !== candidate.id,
  );
}

export interface CandidateOptionsParams {
  readonly directory: WorkspaceDirectory;
  readonly kind: NamedCandidateKind;
  /** Os candidatos que a tarefa tem ao abrir a janela. */
  readonly current: readonly TaskCandidate[];
}

/**
 * O que a janela oferece de um tipo: o que a lista do espaço tem e, no fim, o candidato da tarefa que ela não traz.
 *
 * WHY: a reatribuição grava a lista inteira; a pessoa que saiu do espaço, fora das opções, iria em todo pedido, e o
 * `task` recusaria todos sem que alguém pudesse tirá-la.
 */
export function candidateOptionsOf({
  directory,
  kind,
  current,
}: CandidateOptionsParams): readonly DirectoryEntry[] {
  const options = [...candidateEntriesOf({ directory, kind })];
  for (const candidate of current) {
    const { id } = candidate;
    if (candidate.kind !== kind || id === null) {
      continue;
    }
    if (!options.some((option) => option.id === id)) {
      options.push({ id, name: missingCandidateText(kind) });
    }
  }
  return options;
}
