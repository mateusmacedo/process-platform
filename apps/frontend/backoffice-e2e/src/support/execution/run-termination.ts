import type {
  ActivationRecord,
  JsonObject,
  OutcomeKind,
  RunWaiting,
  TerminationRecord,
} from './records';
import { closeRun } from './run-flow';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';
const TERMINATED = 'terminated';

/** O fato que tira cada espera sem pessoa; a que falta aqui não é simulada no término. */
const WITHDRAWN_FACTS: Readonly<Partial<Record<RunWaiting, string>>> = {
  activity: 'run.activity-withdrawn.v1',
  message: 'run.message-wait-withdrawn.v1',
  signal: 'run.signal-wait-withdrawn.v1',
  time: 'run.timer-withdrawn.v1',
};

export interface RunTerminationRequest {
  readonly runId: string;
  /** O Fim com término a que um caminho chegou. */
  readonly end: TerminationRecord;
  readonly outcome: OutcomeKind;
}

interface Terminating extends RunTerminationRequest {
  readonly world: ExecutionWorld;
}

interface Leaving extends Terminating {
  readonly activation: ActivationRecord;
}

interface TerminationFact extends Terminating {
  readonly type: string;
  readonly body: JsonObject;
}

function recordFact({ world, runId, type, body }: TerminationFact): void {
  world.record({
    run: world.run(runId),
    type,
    body: { runId, ...body },
    actor: SYSTEM_ACTOR,
  });
}

/** A tarefa da pessoa sai: quem a tinha aberta recebe a recusa de tarefa superada. */
function withdrawTask(leaving: Leaving, taskId: string): void {
  const { world, activation } = leaving;
  world.saveTask({ ...world.task(taskId), state: 'superseded' });
  recordFact({
    ...leaving,
    type: 'task.withdrawn.v1',
    body: {
      taskId,
      activationId: activation.activationId,
      reason: TERMINATED,
    },
  });
}

/** A atividade automática em curso é cancelada, sem desfazer o efeito que ela já teve. */
function cancelActivity(leaving: Leaving): void {
  const { activation, end } = leaving;
  recordFact({
    ...leaving,
    type: 'run.activity-cancelled.v1',
    body: {
      activationId: activation.activationId,
      step: activation.step,
      stepName: activation.stepName,
      activityTitle: activation.activityTitle ?? null,
      termination: { ...end },
    },
  });
}

function withdraw(leaving: Leaving): void {
  const { activationId, taskId, waiting, step } = leaving.activation;
  if (taskId !== null) {
    withdrawTask(leaving, taskId);
    return;
  }
  const type = WITHDRAWN_FACTS[waiting];
  if (type === undefined) {
    throw new Error(
      `O e2e não simula o término com a etapa ${step} esperando "${waiting}".`,
    );
  }
  if (waiting === 'activity') {
    cancelActivity(leaving);
  }
  recordFact({ ...leaving, type, body: { activationId, reason: TERMINATED } });
}

/**
 * Um caminho chegou a um Fim com término na raiz: tudo o que estava aberto sai com o motivo `terminated`, o nível é dado
 * por encerrado (`run.scope-terminated.v1`) e a execução fecha na hora, com o desfecho do Fim, sem passar pelas paradas
 * que ainda viriam no roteiro.
 */
export function terminateRun(terminating: Terminating): void {
  const { world, runId, end, outcome } = terminating;
  for (const activation of world.run(runId).activations) {
    withdraw({ ...terminating, activation });
  }
  closeRun({
    world,
    run: world.run(runId),
    cause: 'completed',
    outcome,
    termination: end,
  });
}
