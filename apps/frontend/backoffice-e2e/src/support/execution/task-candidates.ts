import type { GroupReference } from '../board-service/world';
import type { AssigneeRecord, TaskRecord } from './records';
import type { ExecutionWorld } from './world';

const ANYONE_KEY = 'ANYONE';

/** Um candidato da tarefa: uma pessoa, um papel, qualquer membro ou um agrupamento do diretório do workspace. */
export type CandidateRecord = AssigneeRecord | GroupReference;

/** Uma troca de candidatos: a lista nova, por quem e quando. */
export interface CandidatesChange {
  readonly candidates: readonly CandidateRecord[];
  readonly changedBy: string;
  readonly changedAt: string;
}

/** As trocas de cada tarefa, pelo id dela, da mais antiga à mais nova. */
type ChangesByTask = Map<string, readonly CandidatesChange[]>;

/**
 * NOTE: a lista de candidatos é só do `task`; o `run` simulado não a conhece, e o registro da tarefa só guarda o
 * responsável com que ele a despachou.
 */
const CHANGES = new WeakMap<ExecutionWorld, ChangesByTask>();

function changesIn(world: ExecutionWorld): ChangesByTask {
  const known = CHANGES.get(world);
  if (known !== undefined) {
    return known;
  }
  const changes: ChangesByTask = new Map();
  CHANGES.set(world, changes);
  return changes;
}

export interface TaskInWorld {
  readonly world: ExecutionWorld;
  readonly task: TaskRecord;
}

/** As trocas de candidatos da tarefa, da mais antiga à mais nova. */
export function candidateChangesOf({
  world,
  task,
}: TaskInWorld): readonly CandidatesChange[] {
  return changesIn(world).get(task.taskId) ?? [];
}

/** Quem pode assumir a tarefa agora: a última lista dada ou, sem nenhuma, o responsável com que o `run` a despachou. */
export function candidatesOf(on: TaskInWorld): readonly CandidateRecord[] {
  return candidateChangesOf(on).at(-1)?.candidates ?? [on.task.assignee];
}

/** A chave do candidato nos fatos do `task`, como `GROUP#<id>`; qualquer membro não tem id. */
export function candidateKeyOf({ kind, id }: CandidateRecord): string {
  return id === null ? ANYONE_KEY : `${kind.toUpperCase()}#${id}`;
}

/** As chaves dos candidatos, sem repetição e em ordem: as de duas listas iguais são as mesmas. */
function keysOf(candidates: readonly CandidateRecord[]): readonly string[] {
  const keys = new Set(candidates.map(candidateKeyOf));
  return [...keys].sort((left, right) => (left < right ? -1 : 1));
}

export interface CandidatesGiven extends TaskInWorld {
  readonly candidates: readonly CandidateRecord[];
}

export function hasCandidates({
  world,
  task,
  candidates,
}: CandidatesGiven): boolean {
  const current = keysOf(candidatesOf({ world, task }));
  return current.join() === keysOf(candidates).join();
}

/** Dá à tarefa a lista inteira de candidatos, sem repetição e na ordem da chave, como o `task` a guarda. */
export function giveCandidates({
  world,
  task,
  candidates,
}: CandidatesGiven): void {
  const byKey = new Map<string, CandidateRecord>();
  for (const candidate of candidates) {
    byKey.set(candidateKeyOf(candidate), candidate);
  }
  const ordered: CandidateRecord[] = [];
  for (const key of keysOf(candidates)) {
    const candidate = byKey.get(key);
    if (candidate !== undefined) {
      ordered.push(candidate);
    }
  }
  const change: CandidatesChange = {
    candidates: ordered,
    changedBy: world.caller.personId,
    changedAt: new Date().toISOString(),
  };
  const changes = candidateChangesOf({ world, task });
  changesIn(world).set(task.taskId, [...changes, change]);
}
