import type { TaskRecord } from '../execution/records';
import type { TaskInWorld } from '../execution/task-candidates';
import { requireNotFinal } from '../execution/task-rules';
import type { ExecutionWorld } from '../execution/world';

/** Uma mudança de prioridade: para qual, por quem e quando. */
export interface PriorityChange {
  readonly priority: number;
  readonly changedBy: string;
  readonly changedAt: string;
}

/** As mudanças de cada tarefa, pelo id dela, da mais antiga à mais nova. */
type ChangesByTask = Map<string, readonly PriorityChange[]>;

/** NOTE: o registro da tarefa leva a prioridade de agora; a história das mudanças, que só o histórico da tarefa lê, fica aqui. */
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

/** As mudanças de prioridade da tarefa, da mais antiga à mais nova. */
export function priorityChangesOf({
  world,
  task,
}: TaskInWorld): readonly PriorityChange[] {
  return changesIn(world).get(task.taskId) ?? [];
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
  if (task.priority === priority) {
    return task;
  }
  const change: PriorityChange = {
    priority,
    changedBy: world.caller.personId,
    changedAt: new Date().toISOString(),
  };
  const changes = priorityChangesOf({ world, task });
  changesIn(world).set(taskId, [...changes, change]);
  return world.saveTask({ ...task, priority });
}
