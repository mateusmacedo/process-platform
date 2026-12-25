/** A leitura e a gravação da colaboração no rascunho, no formato do membro `declarations.collaboration`. */
import { isRecord, type UnknownRecord } from '@/shared/process/stored-values';

import {
  type Collaboration,
  isEmptyCollaboration,
  type MessageFlow,
  type MessageFlowEnd,
  type Participant,
  type ParticipantProcess,
} from './collaboration';
import { OWN_PROCESS, withTidyOutline } from './collaboration-edits';
import type { BaseElement, Declarations } from './declarations';
import { readDeclarations } from './draft-declarations';
import {
  isFlag,
  isText,
  optional,
  readBase,
  readList,
  type Tally,
} from './draft-members';

const BASE_MEMBERS = ['id', 'documentation', 'extensionElements'] as const;
const COLLABORATION_MEMBERS: ReadonlySet<string> = new Set([
  ...BASE_MEMBERS,
  'name',
  'participants',
  'messageFlows',
]);
const PARTICIPANT_MEMBERS: ReadonlySet<string> = new Set([
  ...BASE_MEMBERS,
  'name',
  'processRef',
  'outlined',
  'partnerEntityRefs',
  'partnerRoleRefs',
]);
const FLOW_MEMBERS: ReadonlySet<string> = new Set([
  ...BASE_MEMBERS,
  'name',
  'sourceRef',
  'targetRef',
]);
const END_MEMBERS: ReadonlySet<string> = new Set([
  'participantRef',
  'elementRef',
]);
const OWN_PROCESS_MEMBERS: ReadonlySet<string> = new Set(['self']);
const VERSION_MEMBERS: ReadonlySet<string> = new Set([
  'definitionId',
  'name',
  'version',
]);

interface KnownMembersParams {
  readonly record: UnknownRecord;
  readonly members: ReadonlySet<string>;
  readonly tally: Tally;
}

/**
 * WHY: o `process` recusa o documento inteiro por um membro da colaboração que não conhece. Ele sai na leitura, e cada
 * um conta como ajuste, para a tela avisar que algo saiu do rascunho.
 */
function countUnknownMembers({ record, members, tally }: KnownMembersParams) {
  for (const member of Object.keys(record)) {
    if (!members.has(member)) {
      tally.count += 1;
    }
  }
}

function isFilled(value: unknown): value is string {
  return isText(value) && value !== '';
}

function isVersionNumber(value: unknown): value is number {
  return Number.isInteger(value) && Number(value) > 0;
}

function readOwnProcess(
  record: UnknownRecord,
  tally: Tally,
): ParticipantProcess | undefined {
  countUnknownMembers({ record, members: OWN_PROCESS_MEMBERS, tally });
  if (record.self === true) {
    return OWN_PROCESS;
  }
  tally.count += 1;
  return undefined;
}

function readProcess(
  value: unknown,
  tally: Tally,
): ParticipantProcess | undefined {
  if (value === undefined || value === null) {
    return undefined;
  }
  if (isRecord(value) && 'self' in value) {
    return readOwnProcess(value, tally);
  }
  if (
    !isRecord(value) ||
    !isFilled(value.definitionId) ||
    !isText(value.name) ||
    !isVersionNumber(value.version)
  ) {
    tally.count += 1;
    return undefined;
  }
  countUnknownMembers({ record: value, members: VERSION_MEMBERS, tally });
  return {
    definitionId: value.definitionId,
    name: value.name,
    version: value.version,
  };
}

function readPartnerRefs(
  value: unknown,
  tally: Tally,
): readonly string[] | undefined {
  const refs = readList({
    value: value ?? undefined,
    read: (item) => (isFilled(item) ? item : null),
    tally,
  });
  return refs.length === 0 ? undefined : refs;
}

function readParticipant(value: unknown, tally: Tally): Participant | null {
  if (!isRecord(value)) {
    return null;
  }
  const base = readBase(value, tally);
  if (base === null) {
    return null;
  }
  countUnknownMembers({ record: value, members: PARTICIPANT_MEMBERS, tally });
  return withTidyOutline({
    ...base,
    name: optional({ record: value, member: 'name', isValid: isText, tally }),
    processRef: readProcess(value.processRef, tally),
    outlined: optional({
      record: value,
      member: 'outlined',
      isValid: isFlag,
      tally,
    }),
    partnerEntityRefs: readPartnerRefs(value.partnerEntityRefs, tally),
    partnerRoleRefs: readPartnerRefs(value.partnerRoleRefs, tally),
  });
}

function readEnd(value: unknown, tally: Tally): MessageFlowEnd | null {
  if (!isRecord(value) || !isFilled(value.participantRef)) {
    return null;
  }
  countUnknownMembers({ record: value, members: END_MEMBERS, tally });
  const elementRef = optional({
    record: value,
    member: 'elementRef',
    isValid: isText,
    tally,
  });
  return { participantRef: value.participantRef, elementRef };
}

function readMessageFlow(value: unknown, tally: Tally): MessageFlow | null {
  if (!isRecord(value)) {
    return null;
  }
  const base = readBase(value, tally);
  if (base === null) {
    return null;
  }
  const sourceRef = readEnd(value.sourceRef, tally);
  const targetRef = readEnd(value.targetRef, tally);
  if (sourceRef === null || targetRef === null) {
    return null;
  }
  countUnknownMembers({ record: value, members: FLOW_MEMBERS, tally });
  const name = optional({
    record: value,
    member: 'name',
    isValid: isText,
    tally,
  });
  return { ...base, name, sourceRef, targetRef };
}

function readCollaboration(
  value: unknown,
  tally: Tally,
): Collaboration | undefined {
  if (value === undefined || value === null) {
    return undefined;
  }
  const base = isRecord(value) ? readBase(value, tally) : null;
  if (!isRecord(value) || base === null) {
    tally.count += 1;
    return undefined;
  }
  countUnknownMembers({ record: value, members: COLLABORATION_MEMBERS, tally });
  return {
    ...base,
    name: optional({ record: value, member: 'name', isValid: isText, tally }),
    participants: readList({
      value: value.participants ?? undefined,
      read: readParticipant,
      tally,
    }),
    messageFlows: readList({
      value: value.messageFlows ?? undefined,
      read: readMessageFlow,
      tally,
    }),
  };
}

/** As definições do processo com a colaboração dele; `undefined` quando o documento não traz definições. */
export function readDeclarationsAndCollaboration(
  value: unknown,
  tally: Tally,
): Declarations | undefined {
  const declarations = readDeclarations(value, tally);
  if (declarations === undefined || !isRecord(value)) {
    return declarations;
  }
  const collaboration = readCollaboration(value.collaboration, tally);
  return collaboration === undefined
    ? declarations
    : { ...declarations, collaboration };
}

/**
 * NOTE: os membros saem sempre na mesma ordem, qualquer que seja a ordem em que a pessoa os preencheu, para dois
 * rascunhos iguais darem o mesmo texto.
 */
function savedBase({ id, documentation, extensionElements }: BaseElement) {
  return { id, documentation, extensionElements };
}

function savedEnd({ participantRef, elementRef }: MessageFlowEnd) {
  return { participantRef, elementRef };
}

function savedParticipant(participant: Participant) {
  const { name, processRef, outlined } = participant;
  const { partnerEntityRefs, partnerRoleRefs } = participant;
  return {
    ...savedBase(participant),
    name,
    processRef,
    outlined,
    partnerEntityRefs,
    partnerRoleRefs,
  };
}

function savedMessageFlow(flow: MessageFlow) {
  return {
    ...savedBase(flow),
    name: flow.name,
    sourceRef: savedEnd(flow.sourceRef),
    targetRef: savedEnd(flow.targetRef),
  };
}

/** A colaboração como o rascunho a grava; sem conteúdo, o membro fica de fora, como no `process`. */
export function savedCollaboration(collaboration: Collaboration | undefined) {
  if (collaboration === undefined || isEmptyCollaboration(collaboration)) {
    return {};
  }
  return {
    collaboration: {
      ...savedBase(collaboration),
      name: collaboration.name,
      participants: collaboration.participants.map(savedParticipant),
      messageFlows: collaboration.messageFlows.map(savedMessageFlow),
    },
  };
}
