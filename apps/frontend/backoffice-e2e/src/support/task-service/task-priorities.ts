import type { TaskRecord } from '../execution/records';
import { requireNotFinal } from '../execution/task-rules';
import type { ExecutionWorld } from '../execution/world';

/** A prioridade da tarefa que ninguém priorizou. */
const DEFAULT_PRIORITY = 5;

/** Uma mudança de prioridade: para qual, por quem e quando. */
export interface PriorityChange {
  readonly priority: number;
  readonly changedBy: string;
  readonly changedAt: string;
}

/** As mudanças de cada tarefa, pelo id dela, da mais antiga à mais nova. */
type ChangesByTask = Map<string, readonly PriorityChange[]>;

/** NOTE: a prioridade é só do `task`; o `run` e o `board` simulados não a leem, e o registro da tarefa não a leva. */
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

/** As mudanças de prioridade da tarefa, da mais antiga à mais nova. */
export function priorityChangesOf({
  world,
  task,
}: TaskInWorld): readonly PriorityChange[] {
  return changesIn(world).get(task.taskId) ?? [];
}

export function priorityOf(on: TaskInWorld): number {
  return priorityChangesOf(on).at(-1)?.priority ?? DEFAULT_PRIORITY;
}

export interface PrioritizeParams {
  readonly world: ExecutionWorld;
  readonly taskId: string;
  readonly priority: number;
}

/**
 * Altera a prioridade, como o `task`: a tarefa final recusa com o erro do estado, e a mesma prioridade não muda nada
 * nem entra no histórico.
 */
export function prioritizeTask({
  world,
  taskId,
  priority,
}: PrioritizeParams): TaskRecord {
  const task = world.task(taskId);
  requireNotFinal(task);
  if (priorityOf({ world, task }) === priority) {
    return task;
  }
  const change: PriorityChange = {
    priority,
    changedBy: world.caller.personId,
    changedAt: new Date().toISOString(),
  };
  const changes = priorityChangesOf({ world, task });
  changesIn(world).set(taskId, [...changes, change]);
  return task;
}
