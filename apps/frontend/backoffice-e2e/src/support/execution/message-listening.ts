import type {
  ActivationRecord,
  AwaitedMessageRecord,
  JsonObject,
  RunRecord,
} from './records';
import { exceptionsOf } from './step-forms';
import { type GraphNode, nodeAt, textOf } from './step-graph';

function recordsOf(value: unknown): readonly JsonObject[] {
  return Array.isArray(value) ? value : [];
}

interface AwaitingNode {
  /** O desenho da versão publicada em que a execução corre. */
  readonly document: JsonObject;
  readonly node: GraphNode;
}

/** Os ids das mensagens que o bloco espera: a da tarefa de recebimento e as das definições de mensagem do evento. */
function messageRefsOf(node: GraphNode): readonly unknown[] {
  if (node.type === 'receive-task') {
    return [node.data.messageRef];
  }
  return recordsOf(node.data.eventDefinitions)
    .filter((definition) => definition.type === 'message')
    .map((definition) => definition.messageRef);
}

/** Os nomes das mensagens que o bloco espera, sem repetir; o desenho que cita uma mensagem não declarada é erro do teste. */
function awaitedNames({ document, node }: AwaitingNode): readonly string[] {
  const declarations = (document.declarations ?? {}) as JsonObject;
  const declared = recordsOf(declarations.messages);
  const names = new Set<string>();
  for (const ref of messageRefsOf(node)) {
    const message = declared.find((candidate) => candidate.id === ref);
    if (message === undefined) {
      throw new Error(
        `O desenho do e2e cita a mensagem ${String(ref)}, que não declara.`,
      );
    }
    names.add(textOf(message.name));
  }
  return [...names];
}

export interface StepAt {
  readonly document: JsonObject;
  readonly step: string;
}

/** As mensagens que a própria etapa espera; vazia na etapa que só espera pelas bordas. */
export function ownMessagesOf({ document, step }: StepAt): readonly string[] {
  const { node } = nodeAt({ document, step });
  const waits = node.type === 'receive-task' || node.type === 'wait-event';
  return waits ? awaitedNames({ document, node }) : [];
}

export interface StopAwaiting {
  readonly document: JsonObject;
  readonly activations: readonly ActivationRecord[];
}

/** As mensagens que as etapas abertas na parada esperam, lidas do bloco de cada uma e das bordas presas a ele. */
export function awaitedMessagesOf({
  document,
  activations,
}: StopAwaiting): readonly AwaitedMessageRecord[] {
  const awaited: AwaitedMessageRecord[] = [];
  const steps = new Set(activations.map((activation) => activation.step));
  for (const step of steps) {
    for (const messageName of ownMessagesOf({ document, step })) {
      awaited.push({ step, messageName, exception: null });
    }
    const { graph, node } = nodeAt({ document, step });
    for (const exception of exceptionsOf({ graph, node })) {
      const boundary = graph.nodes.find(({ id }) => id === exception.id);
      const names =
        boundary === undefined
          ? []
          : awaitedNames({ document, node: boundary });
      for (const messageName of names) {
        awaited.push({ step, messageName, exception });
      }
    }
  }
  return awaited;
}

/** Uma espera da execução pela ativação que ainda está em curso na etapa dela. */
export interface MessageSubscription extends AwaitedMessageRecord {
  readonly activationId: string;
  readonly stepName: string;
}

/** As esperas em curso; a da etapa que já saiu não aparece. */
export function messageSubscriptionsOf(
  run: RunRecord,
): readonly MessageSubscription[] {
  const subscriptions: MessageSubscription[] = [];
  for (const awaited of run.awaitedMessages ?? []) {
    const activation = run.activations.find(
      (candidate) =>
        candidate.step === awaited.step &&
        candidate.compensationOf === undefined,
    );
    if (activation !== undefined) {
      const { activationId, stepName } = activation;
      subscriptions.push({ ...awaited, activationId, stepName });
    }
  }
  return subscriptions;
}
