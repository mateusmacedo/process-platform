import {
  GROUP_KIND_LABELS,
  type GroupKindLabel,
} from '@/shared/api/access-group-labels';
import type {
  TaskCandidate,
  TaskCandidateKind,
} from '@/shared/api/task-candidates-contract';

import type { TaskViewer } from './task-handling';
import {
  type DirectoryEntry,
  entryName,
  type WorkspaceDirectory,
} from './workspace-directory';

/** Os tipos de candidato que a lista do espaço nomeia: todos, menos qualquer membro. */
export type NamedCandidateKind = Exclude<TaskCandidateKind, 'anyone'>;

export const CANDIDATE_KIND_LABELS: Readonly<
  Record<NamedCandidateKind, GroupKindLabel>
> = {
  person: { singular: 'Pessoa', plural: 'Pessoas' },
  role: { singular: 'Papel', plural: 'Papéis' },
  ...GROUP_KIND_LABELS,
};

/** O candidato enquanto a lista do espaço não foi lida. */
const UNREAD_TEXT: Readonly<Record<NamedCandidateKind, string>> = {
  person: 'Uma pessoa do espaço',
  role: 'Um papel do espaço',
  group: 'Um grupo do espaço',
  position: 'Um cargo do espaço',
  unit: 'Uma unidade do espaço',
};

/**
 * O candidato que a lista do espaço não traz.
 *
 * WHY: o `task` não confere se o papel, o grupo, o cargo ou a unidade ainda existe; a tarefa de um deles que foi
 * excluído fica sem quem a assuma, e só este texto conta isso a quem distribui as tarefas.
 */
const MISSING_TEXT: Readonly<Record<NamedCandidateKind, string>> = {
  person: 'Uma pessoa não encontrada no espaço',
  role: 'Um papel não encontrado no espaço',
  group: 'Um grupo não encontrado no espaço',
  position: 'Um cargo não encontrado no espaço',
  unit: 'Uma unidade não encontrada no espaço',
};

export function missingCandidateText(kind: NamedCandidateKind): string {
  return MISSING_TEXT[kind];
}

export interface CandidateEntriesParams {
  readonly directory: WorkspaceDirectory;
  readonly kind: NamedCandidateKind;
}

/** O que a lista do espaço tem de um tipo de candidato, em ordem de nome. */
export function candidateEntriesOf({
  directory,
  kind,
}: CandidateEntriesParams): readonly DirectoryEntry[] {
  if (kind === 'person') {
    return directory.people;
  }
  if (kind === 'role') {
    return directory.roles;
  }
  return directory.groups.filter((group) => group.kind === kind);
}

/** A lista do espaço, `null` enquanto não foi lida, e quem olha, que se vê como "Você". */
interface NamingParams {
  readonly directory: WorkspaceDirectory | null;
  readonly viewer: Pick<TaskViewer, 'personId'>;
}

export interface CandidateTextParams extends NamingParams {
  readonly candidate: TaskCandidate;
}

/** O candidato na tela: "Qualquer membro", "Você", o nome da pessoa ou o tipo com o nome, como "Grupo Fiscal". */
export function candidateText(params: CandidateTextParams): string {
  const { candidate, directory, viewer } = params;
  const { kind, id } = candidate;
  if (kind === 'anyone' || id === null) {
    return 'Qualquer membro';
  }
  if (kind === 'person' && id === viewer.personId) {
    return 'Você';
  }
  if (directory === null) {
    return UNREAD_TEXT[kind];
  }
  const entries = candidateEntriesOf({ directory, kind });
  const name = entryName({ entries, id });
  if (name === undefined) {
    return MISSING_TEXT[kind];
  }
  return kind === 'person'
    ? name
    : `${CANDIDATE_KIND_LABELS[kind].singular} ${name}`;
}

export interface CandidatesTextParams extends NamingParams {
  readonly candidates: readonly TaskCandidate[];
}

/** Os candidatos na tela, na ordem do serviço, separados por vírgula. */
export function candidatesText(params: CandidatesTextParams): string {
  const { candidates, directory, viewer } = params;
  if (candidates.length === 0) {
    return 'Sem candidato';
  }
  const names = candidates.map((candidate) =>
    candidateText({ candidate, directory, viewer }),
  );
  return names.join(', ');
}
