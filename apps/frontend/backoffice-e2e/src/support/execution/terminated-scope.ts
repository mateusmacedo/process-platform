import type { TerminationRecord } from './records';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';

export interface ScopeTermination {
  readonly world: ExecutionWorld;
  readonly runId: string;
  /** O Fim com término a que um caminho chegou. */
  readonly end: TerminationRecord;
}

/** O nível do processo encerrado pelo Fim com término (`run.scope-terminated.v1`), com o que ainda estava aberto. */
export function recordTerminatedScope({
  world,
  runId,
  end,
}: ScopeTermination): void {
  const run = world.run(runId);
  const cancelledActivities = run.activations.filter(
    (activation) => activation.waiting === 'activity',
  );
  world.record({
    run,
    type: 'run.scope-terminated.v1',
    body: {
      runId,
      level: 'process',
      step: end.step,
      stepName: end.name,
      cancelledSteps: run.activations.length,
      cancelledItems: 0,
      cancelledActivities: cancelledActivities.length,
      droppedArrivals: 0,
    },
    actor: SYSTEM_ACTOR,
  });
}
