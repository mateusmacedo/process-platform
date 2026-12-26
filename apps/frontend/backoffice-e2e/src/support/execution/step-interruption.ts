import { withdrawActivity } from './activity-ends';
import { isWithin } from './boundary-listening';
import type { BoundaryTrigger } from './boundary-triggers';
import { dropCollection } from './collections';
import type { ActivationRecord, ExceptionRecord } from './records';
import { leaveActivation } from './waits';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';
const INTERRUPTED = 'interrupted';

export interface StepInterruption {
  readonly world: ExecutionWorld;
  readonly runId: string;
  /** O endereço da atividade da borda; num bloco, tudo o que está dentro dele sai. */
  readonly step: string;
  readonly exception: ExceptionRecord;
  readonly trigger: BoundaryTrigger;
  /** O nome da mensagem, só quando foi ela que interrompeu. */
  readonly messageName?: string;
}

interface Leaving extends StepInterruption {
  readonly activation: ActivationRecord;
}

/** A atividade automática em curso é cancelada, sem desfazer o efeito que ela já teve. */
function cancelActivity(leaving: Leaving): void {
  const { world, runId, activation, exception, trigger, messageName } = leaving;
  const { activationId, step, stepName, activityTitle } = activation;
  world.record({
    run: world.run(runId),
    type: 'run.activity-cancelled.v1',
    body: {
      runId,
      activationId,
      step,
      stepName,
      activityTitle: activityTitle ?? null,
      exception: exception.id,
      exceptionName: exception.name,
      trigger,
      ...(messageName === undefined ? {} : { messageName }),
    },
    actor: SYSTEM_ACTOR,
  });
  withdrawActivity({ world, runId, activationId, reason: INTERRUPTED });
}

/** A tarefa da pessoa é retirada: quem a tinha aberta recebe a recusa de tarefa superada. */
function withdrawTask({ world, runId, activation }: Leaving): void {
  const { activationId, taskId, step } = activation;
  if (taskId === null) {
    throw new Error(
      `O e2e só simula a borda que interrompe uma pessoa ou uma atividade automática, e a etapa ${step} não é nenhuma das duas.`,
    );
  }
  const run = world.run(runId);
  world.saveTask({ ...world.task(taskId), state: 'superseded' });
  world.record({
    run,
    type: 'task.withdrawn.v1',
    body: { runId, taskId, activationId, reason: INTERRUPTED },
    actor: SYSTEM_ACTOR,
  });
  leaveActivation({ world, run, activationId });
}

/** A borda interrompe a atividade: tudo o que ela tinha em curso sai, e a execução anda para a parada seguinte. */
export function interruptStep(interruption: StepInterruption): void {
  const { world, runId, step } = interruption;
  const leaving = world
    .run(runId)
    .activations.filter(
      (candidate) =>
        candidate.compensationOf === undefined &&
        isWithin(candidate.step, step),
    );
  dropCollection({ world, run: world.run(runId), step });
  for (const activation of leaving) {
    if (activation.waiting === 'activity') {
      cancelActivity({ ...interruption, activation });
    } else {
      withdrawTask({ ...interruption, activation });
    }
  }
}
