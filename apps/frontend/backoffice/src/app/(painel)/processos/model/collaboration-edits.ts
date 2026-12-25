/** Edição dos participantes da colaboração do processo, sempre devolvendo uma cópia. */
import {
  type Collaboration,
  isOutlined,
  isOwnProcess,
  isSelf,
  type MessageFlow,
  type MessageFlowEnd,
  type OwnProcess,
  type Participant,
  type ParticipantProcess,
  type PartnerMember,
  participantOf,
} from './collaboration';

export const OWN_PROCESS: OwnProcess = { self: true };

export interface NamedItem {
  readonly name?: string;
}

export interface NextNameParams {
  readonly base: string;
  readonly items: readonly NamedItem[];
}

/** O primeiro `<base> N` que nenhum item tem, a partir de 1. */
export function nextName({ base, items }: NextNameParams): string {
  const taken = new Set(items.map((item) => item.name));
  let count = 1;
  while (taken.has(`${base} ${count}`)) {
    count += 1;
  }
  return `${base} ${count}`;
}

export interface NewParticipantParams {
  /** Ausente no processo que ainda não conversa com ninguém. */
  readonly collaboration: Collaboration | undefined;
  /** O nome do participante que é o próprio processo. */
  readonly processName: string;
  readonly createId: () => string;
}

/**
 * Um participante novo, com um nome sugerido e sem processo. Com o primeiro nasce também o participante que é o próprio
 * processo, que está em toda conversa dele.
 */
export function addParticipant({
  collaboration,
  processName,
  createId,
}: NewParticipantParams): Collaboration {
  const current: Collaboration = collaboration ?? {
    id: createId(),
    participants: [],
    messageFlows: [],
  };
  const existing: readonly Participant[] =
    current.participants.length > 0
      ? current.participants
      : [{ id: createId(), name: processName, processRef: OWN_PROCESS }];
  const added: Participant = {
    id: createId(),
    name: nextName({ base: 'Participante', items: existing }),
  };
  return { ...current, participants: [...existing, added] };
}

export interface ReplaceParams<T> {
  readonly items: readonly T[];
  readonly id: string;
  readonly change: (item: T) => T;
}

export function replaceById<T extends { readonly id: string }>({
  items,
  id,
  change,
}: ReplaceParams<T>): readonly T[] {
  return items.map((item) => (item.id === id ? change(item) : item));
}

export interface ElementChange<T> {
  readonly collaboration: Collaboration;
  readonly id: string;
  readonly change: (current: T) => T;
}

export function changeParticipant({
  collaboration,
  id,
  change,
}: ElementChange<Participant>): Collaboration {
  const items = collaboration.participants;
  return {
    ...collaboration,
    participants: replaceById({ items, id, change }),
  };
}

/** O participante sem o contorno gravado quando ele é o padrão, como o `process` o guarda. */
export function withTidyOutline(participant: Participant): Participant {
  const { outlined, ...rest } = participant;
  return outlined === !isSelf(participant) ? rest : participant;
}

export interface OutlineChange {
  readonly collaboration: Collaboration;
  readonly participantId: string;
  readonly outlined: boolean;
}

export function changeOutline({
  collaboration,
  participantId,
  outlined,
}: OutlineChange): Collaboration {
  return changeParticipant({
    collaboration,
    id: participantId,
    change: (current) => withTidyOutline({ ...current, outlined }),
  });
}

export interface OtherWithoutOutlineParams {
  readonly collaboration: Collaboration;
  readonly participantId: string;
}

/** O outro participante que já está sem contorno: só um Pool pode ficar assim (BPMN 9.2). */
export function otherWithoutOutline({
  collaboration,
  participantId,
}: OtherWithoutOutlineParams): Participant | undefined {
  return collaboration.participants.find(
    (participant) =>
      participant.id !== participantId && !isOutlined(participant),
  );
}

function sameProcess(
  left: ParticipantProcess | undefined,
  right: ParticipantProcess | undefined,
): boolean {
  if (left === undefined || right === undefined) {
    return left === right;
  }
  if (isOwnProcess(left) || isOwnProcess(right)) {
    return isOwnProcess(left) && isOwnProcess(right);
  }
  return left.definitionId === right.definitionId;
}

function releasedEnd(
  end: MessageFlowEnd,
  participantId: string,
): MessageFlowEnd {
  return end.participantRef === participantId
    ? { participantRef: participantId }
    : end;
}

/** Os fluxos do participante com a ponta na borda dele, porque os elementos eram do processo que saiu. */
function withReleasedEnds(
  collaboration: Collaboration,
  participantId: string,
): Collaboration {
  return {
    ...collaboration,
    messageFlows: collaboration.messageFlows.map((flow) => ({
      ...flow,
      sourceRef: releasedEnd(flow.sourceRef, participantId),
      targetRef: releasedEnd(flow.targetRef, participantId),
    })),
  };
}

export interface ProcessChoice {
  readonly collaboration: Collaboration;
  readonly participantId: string;
  /** Ausente quando o participante fica sem processo. */
  readonly processRef: ParticipantProcess | undefined;
}

/** WHY: o próprio processo nasce sem contorno, e um segundo Pool sem contorno seria recusado; ele ganha o dele. */
function withAllowedOutline(
  participant: Participant,
  collaboration: Collaboration,
): Participant {
  const other = otherWithoutOutline({
    collaboration,
    participantId: participant.id,
  });
  return other === undefined || isOutlined(participant)
    ? participant
    : withTidyOutline({ ...participant, outlined: true });
}

/**
 * Troca o processo do participante. Outra versão do mesmo processo mantém as pontas dos fluxos, porque os elementos
 * guardam o id de uma versão para a outra; outro processo, ou nenhum, leva as pontas para a borda do participante.
 */
export function chooseProcess({
  collaboration,
  participantId,
  processRef,
}: ProcessChoice): Collaboration {
  const previous = participantOf(collaboration, participantId)?.processRef;
  const changed = changeParticipant({
    collaboration,
    id: participantId,
    change: (current) =>
      withAllowedOutline(
        withTidyOutline({ ...current, processRef }),
        collaboration,
      ),
  });
  return sameProcess(previous, processRef)
    ? changed
    : withReleasedEnds(changed, participantId);
}

/** Os fluxos cuja ponta deixa o elemento e vai para a borda do participante quando ele passa a usar o processo dado. */
export function flowsReleasedBy({
  collaboration,
  participantId,
  processRef,
}: ProcessChoice): readonly MessageFlow[] {
  const previous = participantOf(collaboration, participantId)?.processRef;
  if (sameProcess(previous, processRef)) {
    return [];
  }
  return collaboration.messageFlows.filter((flow) =>
    [flow.sourceRef, flow.targetRef].some(
      (end) =>
        end.participantRef === participantId && end.elementRef !== undefined,
    ),
  );
}

export interface PartnerChoice {
  readonly participant: Participant;
  readonly member: PartnerMember;
  readonly partnerId: string;
  readonly chosen: boolean;
}

/** O participante com o parceiro marcado ou desmarcado; a lista que fica vazia sai do documento. */
export function withPartner({
  participant,
  member,
  partnerId,
  chosen,
}: PartnerChoice): Participant {
  const others = (participant[member] ?? []).filter((id) => id !== partnerId);
  const refs = chosen ? [...others, partnerId] : others;
  return { ...participant, [member]: refs.length === 0 ? undefined : refs };
}

/** Os fluxos de mensagem que saem do participante ou chegam a ele. */
export function flowsOf(
  collaboration: Collaboration,
  participantId: string,
): readonly MessageFlow[] {
  return collaboration.messageFlows.filter(
    ({ sourceRef, targetRef }) =>
      sourceRef.participantRef === participantId ||
      targetRef.participantRef === participantId,
  );
}

/** Tira o participante e, com ele, os fluxos de mensagem dele. */
export function removeParticipant(
  collaboration: Collaboration,
  participantId: string,
): Collaboration {
  const removed = new Set(
    flowsOf(collaboration, participantId).map((flow) => flow.id),
  );
  return {
    ...collaboration,
    participants: collaboration.participants.filter(
      (participant) => participant.id !== participantId,
    ),
    messageFlows: collaboration.messageFlows.filter(
      (flow) => !removed.has(flow.id),
    ),
  };
}
