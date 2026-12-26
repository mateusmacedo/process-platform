import { armedOn } from './boundary-listening';
import { stepNameOf } from './step-forms';
import { interruptStep } from './step-interruption';
import { documentOf } from './task-opening';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';

export interface CaughtSignal {
  readonly runId: string;
  /** O endereço da atividade em que a borda está presa. */
  readonly step: string;
  /** O id da borda no desenho. */
  readonly boundary: string;
  /** O nome do sinal que outro processo ou outro sistema lançou. */
  readonly signalName: string;
}

interface SignalCatch extends CaughtSignal {
  readonly world: ExecutionWorld;
}

/** A borda ativa captura o sinal (`run.signal-caught.v1`) e, quando interrompe, tira a atividade. */
export function catchSignal(caught: SignalCatch): void {
  const { world, runId, step, boundary, signalName } = caught;
  const run = world.run(runId);
  const armed = armedOn({ world, run, step }).find(
    ({ exception, trigger }) =>
      exception.id === boundary && trigger === 'signal',
  );
  if (armed === undefined) {
    throw new Error(
      `A execução ${runId} não escuta sinal pela borda ${boundary} da etapa ${step}.`,
    );
  }
  const { exception } = armed;
  world.record({
    run,
    type: 'run.signal-caught.v1',
    body: {
      runId,
      step,
      stepName: stepNameOf({ document: documentOf({ world, run }), step }),
      signalName,
      exception: exception.id,
      exceptionName: exception.name,
      interrupting: exception.interrupting,
    },
    actor: SYSTEM_ACTOR,
  });
  if (exception.interrupting) {
    interruptStep({ world, runId, step, exception, trigger: 'signal' });
  }
}
