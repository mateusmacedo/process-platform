import { ownMessagesOf } from './message-listening';
import type { ActivationRecord } from './records';
import type { ScriptWait } from './run-scripts';
import { eventNameOf, stepNameOf } from './step-forms';
import { documentOf, type RunAt, type StepOpening } from './task-opening';

/** As esperas que esta abertura trata: o temporizador, o sinal e a mensagem; a execução filha tem a abertura própria. */
export type EventWait = Extract<
  ScriptWait,
  { kind: 'time' | 'signal' | 'message' }
>;

export interface WaitOpening extends StepOpening {
  readonly wait: EventWait;
}

interface OpenedWait {
  readonly activationId: string;
  readonly step: string;
  readonly stepName: string;
}

interface TimerOpening extends RunAt {
  readonly opened: OpenedWait;
  readonly dueAt: string;
}

interface SignalOpening extends RunAt {
  readonly opened: OpenedWait;
  readonly eventName: string | undefined;
  readonly dueAt: string | undefined;
}

function withoutTask(opened: OpenedWait): Omit<ActivationRecord, 'waiting'> {
  return { ...opened, taskId: null, milestone: null };
}

/** A etapa que espera o tempo: `run.timer-started.v1` com o vencimento, e nenhuma tarefa. */
function openTimer({
  world,
  run,
  opened,
  dueAt,
}: TimerOpening): ActivationRecord {
  world.record({
    run,
    type: 'run.timer-started.v1',
    body: { runId: run.runId, ...opened, dueAt },
  });
  return { ...withoutTask(opened), waiting: 'time', dueAt };
}

/** A etapa que espera um sinal: `run.signal-wait-started.v1` com o evento do bloco e o prazo, quando há. */
function openSignalWait({
  world,
  run,
  opened,
  eventName,
  dueAt,
}: SignalOpening): ActivationRecord {
  world.record({
    run,
    type: 'run.signal-wait-started.v1',
    body: {
      runId: run.runId,
      ...opened,
      ...(eventName === undefined ? {} : { eventName }),
      ...(dueAt === undefined ? {} : { dueAt }),
    },
  });
  return { ...withoutTask(opened), waiting: 'signal', eventName, dueAt };
}

interface MessageOpening extends RunAt {
  readonly opened: OpenedWait;
  readonly messageNames: readonly string[];
  readonly dueAt: string | undefined;
}

/** A etapa que espera uma mensagem declarada: `run.message-wait-started.v1` com os nomes e o prazo, quando há. */
function openMessageWait({
  world,
  run,
  opened,
  messageNames,
  dueAt,
}: MessageOpening): ActivationRecord {
  world.record({
    run,
    type: 'run.message-wait-started.v1',
    body: {
      runId: run.runId,
      ...opened,
      messageNames: [...messageNames],
      ...(dueAt === undefined ? {} : { dueAt }),
    },
  });
  return { ...withoutTask(opened), waiting: 'message', dueAt };
}

/**
 * A etapa do roteiro que espera o tempo, um sinal ou uma mensagem, como a semântica 2 a abre: a ativação nasce sem
 * tarefa, com o nome da etapa e o que ela espera lidos do bloco da versão publicada.
 */
export function openWait({
  world,
  run,
  scripted,
  wait,
}: WaitOpening): ActivationRecord {
  const document = documentOf({ world, run });
  const opened: OpenedWait = {
    activationId: `activation-${world.nextNumber()}`,
    step: scripted.step,
    stepName: stepNameOf({ document, step: scripted.step }),
  };
  if (wait.kind === 'time') {
    return openTimer({ world, run, opened, dueAt: wait.dueAt });
  }
  if (wait.kind === 'message') {
    const messageNames = ownMessagesOf({ document, step: scripted.step });
    return openMessageWait({
      world,
      run,
      opened,
      messageNames,
      dueAt: wait.dueAt,
    });
  }
  return openSignalWait({
    world,
    run,
    opened,
    eventName: eventNameOf({ document, step: scripted.step }),
    dueAt: wait.dueAt,
  });
}
