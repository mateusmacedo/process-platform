import type { RunRecord, TaskRecord } from './records';
import type { ExecutionWorld } from './world';

export interface RunStateChange {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
  /** Quem grava o fato; sem ele, a pessoa logada no e2e. */
  readonly actor?: string;
}

interface TaskStateChange {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
  readonly from: TaskRecord['state'];
  readonly to: TaskRecord['state'];
}

/** A pausa bloqueia as tarefas abertas da execução, e a retomada as abre de novo, como o `task` faz. */
function moveTasks({ world, run, from, to }: TaskStateChange): void {
  for (const task of world.tasks) {
    if (task.runId === run.runId && task.state === from) {
      world.saveTask({ ...task, state: to });
    }
  }
}

/** A execução pausa (`run.paused.v1`): o pedido pendente sai e as tarefas abertas dela passam a bloqueadas. */
export function pauseRun({ world, run, actor }: RunStateChange): void {
  const changed = world.saveRun({ ...run, lifecycle: 'paused', pending: null });
  world.record({ run: changed, type: 'run.paused.v1', actor });
  moveTasks({ world, run: changed, from: 'open', to: 'blocked' });
}

/** A execução retoma (`run.resumed.v1`): o pedido pendente sai e as tarefas bloqueadas voltam a abertas. */
export function resumeRun({ world, run, actor }: RunStateChange): void {
  const changed = world.saveRun({ ...run, lifecycle: 'active', pending: null });
  world.record({ run: changed, type: 'run.resumed.v1', actor });
  moveTasks({ world, run: changed, from: 'blocked', to: 'open' });
}
