/** Edição dos fluxos de mensagem da colaboração do processo, sempre devolvendo uma cópia. */
import type {
  Collaboration,
  FlowEndMember,
  MessageFlow,
  MessageFlowEnd,
} from './collaboration';
import {
  type ElementChange,
  nextName,
  replaceById,
} from './collaboration-edits';

/** Um fluxo de mensagem liga dois participantes diferentes. */
export const FLOW_PARTICIPANTS = 2;

export function changeMessageFlow({
  collaboration,
  id,
  change,
}: ElementChange<MessageFlow>): Collaboration {
  const items = collaboration.messageFlows;
  return {
    ...collaboration,
    messageFlows: replaceById({ items, id, change }),
  };
}

export interface NewMessageFlowParams {
  readonly collaboration: Collaboration;
  readonly id: string;
}

/** Um fluxo novo, da borda do primeiro participante para a do segundo; sem os dois, nada muda. */
export function addMessageFlow({
  collaboration,
  id,
}: NewMessageFlowParams): Collaboration {
  const { participants, messageFlows } = collaboration;
  if (participants.length < FLOW_PARTICIPANTS) {
    return collaboration;
  }
  const [source, target] = participants;
  const added: MessageFlow = {
    id,
    name: nextName({ base: 'Fluxo', items: messageFlows }),
    sourceRef: { participantRef: source.id },
    targetRef: { participantRef: target.id },
  };
  return { ...collaboration, messageFlows: [...messageFlows, added] };
}

export interface FlowEndChange {
  readonly flow: MessageFlow;
  readonly member: FlowEndMember;
  readonly end: MessageFlowEnd;
}

export function withFlowEnd({ flow, member, end }: FlowEndChange): MessageFlow {
  return { ...flow, [member]: end };
}

/** O mesmo fluxo no sentido contrário. */
export function inverted(flow: MessageFlow): MessageFlow {
  return { ...flow, sourceRef: flow.targetRef, targetRef: flow.sourceRef };
}

export function removeMessageFlow(
  collaboration: Collaboration,
  flowId: string,
): Collaboration {
  return {
    ...collaboration,
    messageFlows: collaboration.messageFlows.filter(
      (flow) => flow.id !== flowId,
    ),
  };
}
