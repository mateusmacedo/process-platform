import { withdrawActivity } from './activity-ends';
import { correlate } from './correlation';
import {
  type MessageSubscription,
  messageSubscriptionsOf,
} from './message-listening';
import type {
  ActivationRecord,
  ExceptionRecord,
  JsonObject,
  RunRecord,
} from './records';
import { nodeAt } from './step-graph';
import { documentOf } from './task-opening';
import { refuse, resolveWait } from './waits';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';
const RECEIVED_EXIT = 'received';

export interface MessageRequest {
  readonly world: ExecutionWorld;
  readonly runId: string;
  readonly activationId: string;
  readonly messageName: string;
  readonly values: JsonObject;
}

/** O recibo da mensagem, como o `run` o devolve com `202`: a mensagem gravada, a caminho do motor. */
export interface MessageReceipt {
  readonly activationId: string;
  readonly messageName: string;
  readonly receivedAt: string;
}

interface Delivery {
  readonly world: ExecutionWorld;
  readonly runId: string;
  readonly activation: ActivationRecord;
  readonly subscription: MessageSubscription;
}

/** A espera por evento sai pelo `received`; a tarefa de recebimento só tem a saída única e sai sem dizer qual. */
function deliverToStep({ world, runId, activation }: Delivery): void {
  const run = world.run(runId);
  const document = documentOf({ world, run });
  const { node } = nodeAt({ document, step: activation.step });
  const exits = node.type === 'wait-event' ? [RECEIVED_EXIT] : [];
  resolveWait({ world, run, activation, exits });
}

interface BoundaryDelivery extends Delivery {
  readonly exception: ExceptionRecord;
}

/**
 * A borda captura a mensagem: a que não interrompe deixa a etapa como está, e a que interrompe a atividade em curso a
 * cancela, com o aviso de que o efeito pode ter ocorrido.
 *
 * NOTE: a borda que interrompe a etapa de uma pessoa não é simulada: a tarefa teria de ser retirada do `task`.
 */
function deliverToBoundary(delivery: BoundaryDelivery): void {
  const { world, runId, activation, exception, subscription } = delivery;
  const { activationId, step, stepName } = activation;
  const { messageName } = subscription;
  const run = world.run(runId);
  world.record({
    run,
    type: 'run.message-caught.v1',
    body: {
      runId,
      step,
      stepName,
      exception: exception.id,
      exceptionName: exception.name,
      messageName,
      interrupting: exception.interrupting,
    },
    actor: SYSTEM_ACTOR,
  });
  if (!exception.interrupting) {
    return;
  }
  if (activation.waiting !== 'activity') {
    throw new Error(
      `O e2e só simula a borda que interrompe uma atividade automática, e a etapa ${step} não é uma.`,
    );
  }
  world.record({
    run,
    type: 'run.activity-cancelled.v1',
    body: {
      runId,
      activationId,
      step,
      stepName,
      activityTitle: activation.activityTitle ?? null,
      messageName,
    },
    actor: SYSTEM_ACTOR,
  });
  withdrawActivity({ world, runId, activationId, reason: 'interrupted' });
}

/** A mensagem que já casou chega à espera: à própria etapa ou à borda que a captura. */
function deliver(delivery: Delivery): void {
  const { exception } = delivery.subscription;
  if (exception === null) {
    deliverToStep(delivery);
  } else {
    deliverToBoundary({ ...delivery, exception });
  }
}

/** A mensagem que outro sistema ou outra execução publica pelo nome, sem dizer a quem. */
export interface MessagePublication {
  readonly world: ExecutionWorld;
  readonly messageName: string;
  readonly values: JsonObject;
}

interface PublicationToRun extends MessagePublication {
  readonly run: RunRecord;
}

/** Entrega a mensagem a cada espera dela na execução, se casar pelos dados do processo; devolve quantas a receberam. */
function deliverByPredicate(publication: PublicationToRun): number {
  const { world, run, messageName, values } = publication;
  const document = documentOf({ world, run });
  const found = correlate({ document, run, messageName, values });
  if (found.refusal !== null || !found.byPredicate) {
    return 0;
  }
  world.saveRun({ ...run, correlationKeys: found.keys });
  let delivered = 0;
  for (const subscription of messageSubscriptionsOf(run)) {
    const activation = run.activations.find(
      ({ activationId }) => activationId === subscription.activationId,
    );
    if (activation !== undefined && subscription.messageName === messageName) {
      deliver({ world, runId: run.runId, activation, subscription });
      delivered += 1;
    }
  }
  return delivered;
}

/**
 * A mensagem publicada pelo nome chega a todas as esperas em que casa uma chave calculada pelos dados do processo, em
 * qualquer execução em curso.
 *
 * NOTE: a entrega a uma execução só, pela chave da conversa ou só pelo nome, não é simulada: a mensagem que ninguém
 * recebe por predicado é erro do teste.
 */
export function publishMessage(publication: MessagePublication): void {
  const { world, messageName } = publication;
  let delivered = 0;
  for (const run of world.listRuns({ lifecycle: 'active' })) {
    delivered += deliverByPredicate({ ...publication, run });
  }
  if (delivered === 0) {
    throw new Error(
      `Nenhuma espera de "${messageName}" casa pelos dados do processo com a mensagem publicada.`,
    );
  }
}

/**
 * A mensagem registrada pela pessoa, como o `run` a aceita: a execução encerrada (ou em cancelamento) recusa com
 * `run_closed`, e a ativação que não espera essa mensagem, com `activation_not_waiting`. Aceita, ela fica na linha do
 * tempo (`run.message-requested.v1`) e o motor a aplica na hora, na etapa ou na borda que a espera, depois de conferir as
 * chaves de correlação; a que ele recusa só ganha o `run.message-rejected.v1`.
 */
export function receiveMessage(request: MessageRequest): MessageReceipt {
  const { world, runId, activationId, messageName, values } = request;
  const run = world.run(runId);
  if (run.lifecycle === 'closed' || run.lifecycle === 'cancelling') {
    refuse('run_closed', 'A execução já terminou.');
  }
  const subscription = messageSubscriptionsOf(run).find(
    (candidate) =>
      candidate.activationId === activationId &&
      candidate.messageName === messageName,
  );
  const activation = run.activations.find(
    (candidate) => candidate.activationId === activationId,
  );
  if (subscription === undefined || activation === undefined) {
    refuse('activation_not_waiting', 'A etapa não espera essa mensagem.');
  }
  const receipt = {
    activationId,
    messageName,
    receivedAt: new Date().toISOString(),
  };
  const messageId = `message-${world.nextNumber()}`;
  world.record({
    run,
    type: 'run.message-requested.v1',
    body: {
      runId,
      activationId,
      messageName,
      messageId,
      values: { ...values },
    },
  });
  const document = documentOf({ world, run });
  const correlation = correlate({ document, run, messageName, values });
  if (correlation.refusal !== null) {
    const reason = correlation.refusal;
    world.record({
      run,
      type: 'run.message-rejected.v1',
      body: { runId, activationId, messageName, messageId, reason },
      actor: SYSTEM_ACTOR,
    });
    return receipt;
  }
  world.saveRun({ ...run, correlationKeys: correlation.keys });
  deliver({ world, runId, activation, subscription });
  return receipt;
}
