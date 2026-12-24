import {
  isFilledText,
  isRecord,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';

import { GROUP_KINDS, type GroupKind, listOf } from './access-contract';

/** O teto de candidatos de uma tarefa no `task` (`TaskCandidates.MAX`). */
export const MAX_TASK_CANDIDATES = 20;

/**
 * O que um candidato aponta: uma pessoa, um papel do workspace, um agrupamento do diretório dele ou qualquer membro com
 * a permissão.
 */
export type TaskCandidateKind = 'person' | 'role' | GroupKind | 'anyone';

/** Um dono potencial da tarefa: o id da pessoa, do papel ou do agrupamento, e `null` em qualquer membro. */
export interface TaskCandidate {
  readonly kind: TaskCandidateKind;
  readonly id: string | null;
}

export const ANY_MEMBER: TaskCandidate = { kind: 'anyone', id: null };

const CANDIDATE_KINDS: readonly TaskCandidateKind[] = [
  'person',
  'role',
  ...GROUP_KINDS,
  'anyone',
];

/** Quem pode assumir a tarefa e se quem a leu é um deles, como o `task` os devolve. */
export interface TaskOwnership {
  /** Os donos potenciais da tarefa: qualquer um deles a assume. Qualquer membro vem sozinho. */
  readonly candidates: readonly TaskCandidate[];
  /**
   * Se quem leu a tarefa responde por ela. Não diz se ela está livre, no prazo ou fora da pausa, nem se a pessoa tem
   * `tasks:complete`.
   */
  readonly eligible: boolean;
}

function toCandidate(value: unknown): TaskCandidate | null {
  if (!isRecord(value)) {
    return null;
  }
  const kind = knownOption({ value: value.kind, options: CANDIDATE_KINDS });
  if (kind === undefined) {
    return null;
  }
  if (kind === 'anyone') {
    return ANY_MEMBER;
  }
  return isFilledText(value.id) ? { kind, id: value.id } : null;
}

/**
 * Lê os candidatos e se quem pede responde pela tarefa; `null` quando um dos dois falta ou sai do contrato.
 *
 * WHY: a janela de reatribuir começa pelos candidatos lidos e grava a lista inteira; o que o painel não entende não pode
 * virar "qualquer membro" nem sumir da lista sem ninguém ver.
 */
export function toTaskOwnership(value: UnknownRecord): TaskOwnership | null {
  const { eligible } = value;
  const candidates = listOf(value.candidates, toCandidate);
  if (candidates === null || typeof eligible !== 'boolean') {
    return null;
  }
  return { candidates, eligible };
}
