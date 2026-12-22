import { openIncident, reopenTask } from './incidents';
import type { TaskRecord } from './records';
import { resolveStep } from './run-entries';
import { expiryOf } from './step-settings';
import { documentOf } from './task-opening';
import type { ExecutionWorld } from './world';

const EXPIRED_EXIT = 'expired';
const SYSTEM_ACTOR = 'system';
/**
 * WHY: a tarefa final não muda com o vencimento, como no `task`; a decidida também não, porque o `run` simulado já
 * aplicou a decisão e a etapa não está mais em curso.
 */
const WITHDRAWABLE: ReadonlySet<TaskRecord['state']> = new Set([
  'open',
  'blocked',
]);

export interface TaskExpiry {
  readonly world: ExecutionWorld;
  readonly taskId: string;
}

/**
 * O prazo da tarefa venceu, e o temporizador do `run` disparou: a tarefa fica vencida (`task.withdrawn.v1` com o motivo
 * `expired`), e o `run` faz o que o bloco manda em `onExpiry`: sem política, o caminho "Prazo expirado" (a execução
 * segue para a parada seguinte do roteiro); `open-incident`, a etapa para num incidente (`task-expired`); `reassign`, a
 * etapa abre de novo com o responsável da política, ou com o da tarefa vencida quando a política não tem um válido.
 */
export function expireTask({ world, taskId }: TaskExpiry): TaskRecord {
  const task = world.task(taskId);
  if (!WITHDRAWABLE.has(task.state)) {
    return task;
  }
  const expired = world.saveTask({ ...task, state: 'expired' });
  const run = world.run(task.runId);
  world.record({
    run,
    type: 'task.withdrawn.v1',
    body: { taskId, step: task.step, reason: EXPIRED_EXIT },
    actor: SYSTEM_ACTOR,
  });
  const policy = expiryOf({
    document: documentOf({ world, run }),
    step: task.step,
  });
  const activation = run.activations.find(
    (candidate) => candidate.taskId === taskId,
  );
  if (policy.kind === 'open-incident' && activation !== undefined) {
    openIncident({ world, run, activation, cause: 'task-expired', task });
  } else if (policy.kind === 'reassign' && activation !== undefined) {
    reopenTask({
      world,
      run,
      activationId: activation.activationId,
      task,
      assignee: policy.assignee ?? task.assignee,
    });
  } else {
    resolveStep({ world, run, task: expired, exits: [EXPIRED_EXIT] });
  }
  return expired;
}
