import {
  type Collaboration,
  type MessageFlow,
  type MessageFlowEnd,
  messageFlowName,
  participantName,
  participantOf,
} from './collaboration';

function endName(collaboration: Collaboration, end: MessageFlowEnd): string {
  const participant = participantOf(collaboration, end.participantRef);
  return participant === undefined
    ? 'um participante que não existe'
    : participantName(participant);
}

function flowDescription(
  collaboration: Collaboration,
  flow: MessageFlow,
): string {
  const source = endName(collaboration, flow.sourceRef);
  const target = endName(collaboration, flow.targetRef);
  return `${messageFlowName(flow)}, de ${source} para ${target}`;
}

/**
 * O texto de quem tem o id na colaboração: o nome do participante, o do fluxo com os participantes que ele liga ou o da
 * própria colaboração. `undefined` quando o id não é de nenhum deles.
 */
export function elementDescription(
  collaboration: Collaboration,
  id: string,
): string | undefined {
  const participant = participantOf(collaboration, id);
  if (participant !== undefined) {
    return participantName(participant);
  }
  const flow = collaboration.messageFlows.find((item) => item.id === id);
  if (flow !== undefined) {
    return flowDescription(collaboration, flow);
  }
  return id === collaboration.id
    ? collaboration.name?.trim() || 'Colaboração sem nome'
    : undefined;
}
