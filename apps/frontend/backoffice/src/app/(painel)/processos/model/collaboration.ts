/**
 * Com quem o processo conversa, a `Collaboration` do BPMN: os participantes e os fluxos de mensagem entre eles, no
 * formato do membro `declarations.collaboration` do documento.
 */
import type { CalledProcess } from './blocks';
import type { BaseElement } from './declarations';

/** O participante é o próprio processo do documento; um só pode ser. */
export interface OwnProcess {
  readonly self: true;
}

/** O processo do participante: o do documento ou uma versão publicada de outro processo do espaço. */
export type ParticipantProcess = OwnProcess | CalledProcess;

export interface Participant extends BaseElement {
  readonly name?: string;
  /** Ausente no participante de que só se conhece a borda, a caixa-preta do BPMN. */
  readonly processRef?: ParticipantProcess;
  /** Se o Pool tem contorno; só existe quando difere do padrão, que `isOutlined` diz. */
  readonly outlined?: boolean;
  /** As empresas do cadastro de parceiros, pelo id. */
  readonly partnerEntityRefs?: readonly string[];
  /** Os papéis do cadastro de parceiros, pelo id. */
  readonly partnerRoleRefs?: readonly string[];
}

/** Uma ponta do fluxo: a borda do participante ou, com `elementRef`, um elemento do processo dele. */
export interface MessageFlowEnd {
  readonly participantRef: string;
  /** O endereço do elemento, com `/` entre os níveis de subprocesso. */
  readonly elementRef?: string;
}

export interface MessageFlow extends BaseElement {
  readonly name?: string;
  readonly sourceRef: MessageFlowEnd;
  readonly targetRef: MessageFlowEnd;
}

/** O membro do fluxo que guarda a ponta: a origem ou o destino. */
export type FlowEndMember = 'sourceRef' | 'targetRef';

/** O membro do participante que guarda os parceiros: as empresas ou os papéis. */
export type PartnerMember = 'partnerEntityRefs' | 'partnerRoleRefs';

export interface Collaboration extends BaseElement {
  readonly name?: string;
  readonly participants: readonly Participant[];
  readonly messageFlows: readonly MessageFlow[];
}

export function isOwnProcess(
  process: ParticipantProcess | undefined,
): process is OwnProcess {
  return process !== undefined && 'self' in process;
}

export function isSelf(participant: Participant): boolean {
  return isOwnProcess(participant.processRef);
}

/** O contorno do Pool: sem ele no próprio processo e com ele nos outros, quando o participante não diz. */
export function isOutlined(participant: Participant): boolean {
  return participant.outlined ?? !isSelf(participant);
}

export function participantName({ name }: Pick<Participant, 'name'>): string {
  return name?.trim() || 'Participante sem nome';
}

export function messageFlowName({ name }: Pick<MessageFlow, 'name'>): string {
  return name?.trim() || 'Fluxo sem nome';
}

export function participantOf(
  collaboration: Collaboration,
  participantId: string,
): Participant | undefined {
  return collaboration.participants.find(
    (participant) => participant.id === participantId,
  );
}

function describesItself(collaboration: Collaboration): boolean {
  const { name, documentation = [], extensionElements = {} } = collaboration;
  return (
    name !== undefined ||
    documentation.length > 0 ||
    Object.keys(extensionElements).length > 0
  );
}

/**
 * WHY: a mesma conta do `process`: a colaboração só com o id vale como nenhuma, e o documento fica sem o membro, igual
 * ao de quem nunca declarou participante.
 */
export function isEmptyCollaboration(
  collaboration: Collaboration | undefined,
): boolean {
  return (
    collaboration === undefined ||
    (collaboration.participants.length === 0 &&
      collaboration.messageFlows.length === 0 &&
      !describesItself(collaboration))
  );
}

/** Os ids da colaboração, dos participantes e dos fluxos, que não se repetem entre as definições do documento. */
export function collaborationIds(
  collaboration: Collaboration | undefined,
): readonly string[] {
  if (collaboration === undefined) {
    return [];
  }
  const { id, participants, messageFlows } = collaboration;
  return [
    id,
    ...participants.map((participant) => participant.id),
    ...messageFlows.map((flow) => flow.id),
  ];
}
