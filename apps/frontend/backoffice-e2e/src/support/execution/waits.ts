import { ServiceRefusal } from '../service-refusal';
import { isStopDone } from './ad-hoc-activations';
import { settleRace } from './event-race';
import type { ActivationRecord, RunRecord } from './records';
import { enterStop } from './run-flow';
import type { ExecutionWorld } from './world';

const CONFLICT = 409;
const SYSTEM_ACTOR = 'system';
const RECEIVED_EXIT = 'received';

export interface ActivationLeaving {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
  readonly activationId: string;
}

/** A ativação sai das em curso e, sem nenhuma em curso, abre a parada seguinte do roteiro. */
export function leaveActivation({
  world,
  run,
  activationId,
}: ActivationLeaving): void {
  const activations = run.activations.filter(
    (candidate) => candidate.activationId !== activationId,
  );
  const remaining = world.saveRun({ ...run, activations });
  if (isStopDone(activations)) {
    enterStop({ world, run: remaining, stop: remaining.stop + 1 });
  }
}

export interface WaitResolution {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
  readonly activation: ActivationRecord;
  readonly exits: readonly string[];
}

/**
 * A etapa resolvida pelo `run` sem decisão de pessoa (`run.step-decided.v1`, gravado pelo sistema): a ativação sai das
 * em curso, com as que disputavam uma Decisão por evento com ela, e a execução anda.
 */
export function resolveWait({
  world,
  run,
  activation,
  exits,
}: WaitResolution): void {
  const settled = settleRace({ world, run, winner: activation });
  world.record({
    run,
    type: 'run.step-decided.v1',
    body: {
      activationId: activation.activationId,
      step: activation.step,
      stepName: activation.stepName,
      exits: [...exits],
    },
    actor: SYSTEM_ACTOR,
  });
  leaveActivation({
    world,
    run: settled,
    activationId: activation.activationId,
  });
}

export interface TimerElapse {
  readonly world: ExecutionWorld;
  readonly runId: string;
  readonly activationId: string;
}

/** O temporizador venceu: a etapa segue sem exits, como o `run` a resolve, e a execução anda para a parada seguinte. */
export function elapseTimer({ world, runId, activationId }: TimerElapse): void {
  const run = world.run(runId);
  const activation = run.activations.find(
    (candidate) =>
      candidate.activationId === activationId && candidate.waiting === 'time',
  );
  if (activation === undefined) {
    throw new Error(
      `A execução ${runId} não tem o temporizador ${activationId} em curso.`,
    );
  }
  resolveWait({ world, run, activation, exits: [] });
}

export interface SignalRequest {
  readonly world: ExecutionWorld;
  readonly runId: string;
  readonly activationId: string;
  readonly eventName: string;
}

/** O recibo do sinal, como o `run` o devolve com `202`: o sinal gravado, a caminho do motor. */
export interface SignalReceipt {
  readonly activationId: string;
  readonly eventName: string;
  readonly receivedAt: string;
}

/** A recusa do `run` com `409` e o código do motivo. */
export function refuse(code: string, message: string): never {
  throw new ServiceRefusal({ status: CONFLICT, code, message });
}

/**
 * A ativação que recebe o sinal: espera um sinal e, quando o bloco define o evento, é esse o evento; sem ele, qualquer
 * nome vale. O sinal já entregue deixa a ativação, e o atrasado cai aqui.
 */
function receiverOf(
  run: RunRecord,
  { activationId, eventName }: SignalRequest,
): ActivationRecord | undefined {
  return run.activations.find(
    (candidate) =>
      candidate.activationId === activationId &&
      candidate.waiting === 'signal' &&
      (candidate.eventName === undefined || candidate.eventName === eventName),
  );
}

/**
 * O sinal registrado pela pessoa, como o `run` o aceita: a execução encerrada (ou em cancelamento) recusa com
 * `run_closed`, e a ativação que não espera esse evento, com `activation_not_waiting`. Aceito, o sinal fica na linha do
 * tempo (`run.signal-requested.v1`) e o motor o aplica na hora: a etapa sai pelo `received`.
 */
export function receiveSignal(request: SignalRequest): SignalReceipt {
  const { world, runId, activationId, eventName } = request;
  const run = world.run(runId);
  if (run.lifecycle === 'closed' || run.lifecycle === 'cancelling') {
    refuse('run_closed', 'A execução já terminou.');
  }
  const activation = receiverOf(run, request);
  if (activation === undefined) {
    refuse('activation_not_waiting', 'A etapa não espera este sinal.');
  }
  world.record({
    run,
    type: 'run.signal-requested.v1',
    body: {
      runId,
      activationId,
      eventName,
      signalId: `signal-${world.nextNumber()}`,
    },
  });
  resolveWait({
    world,
    run: world.run(runId),
    activation,
    exits: [RECEIVED_EXIT],
  });
  return { activationId, eventName, receivedAt: new Date().toISOString() };
}
