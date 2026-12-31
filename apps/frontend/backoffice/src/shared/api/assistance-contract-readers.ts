import {
  isCount,
  isFilledText,
  isPositiveInteger,
  isRecord,
  knownOption,
  optionalText,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';
import {
  ASSISTANCE_PROVIDERS,
  type AssistanceSpend,
  PART_KINDS,
  type ProposedExample,
  type ProposedExampleValue,
  SUGGESTION_OPERATION_TYPES,
  SUGGESTION_STAGES,
  SUGGESTION_STATUSES,
  type SuggestionData,
  type SuggestionOperation,
  type SuggestionPart,
  type SuggestionPartContent,
  type SuggestionProposal,
  type SuggestionQuestion,
  type SuggestionState,
  type UnguaranteedData,
} from './assistance-contract';

export interface SettingsBody {
  readonly enabled: boolean;
  readonly provider?: (typeof ASSISTANCE_PROVIDERS)[number];
  readonly spend?: AssistanceSpend;
}

const MONTH = /^\d{4}-(0[1-9]|1[0-2])$/;

// WHY: os três campos vêm juntos ou não vêm; um conjunto incompleto não diz o gasto e não derruba a configuração.
function toSpend(value: Record<string, unknown>): AssistanceSpend | undefined {
  const { spendLimitMicrosUsd, spendCommittedMicrosUsd, spendMonth } = value;
  if (
    !isCount(spendLimitMicrosUsd) ||
    !isCount(spendCommittedMicrosUsd) ||
    typeof spendMonth !== 'string' ||
    !MONTH.test(spendMonth)
  ) {
    return undefined;
  }
  return {
    limitMicrosUsd: spendLimitMicrosUsd,
    committedMicrosUsd: spendCommittedMicrosUsd,
    month: spendMonth,
  };
}

export function toSettingsBody(value: unknown): SettingsBody | null {
  if (!isRecord(value) || typeof value.enabled !== 'boolean') {
    return null;
  }
  const spend = toSpend(value);
  const body = {
    enabled: value.enabled,
    ...(spend === undefined ? {} : { spend }),
  };
  if (value.provider === undefined) {
    return body;
  }
  const provider = knownOption({
    value: value.provider,
    options: ASSISTANCE_PROVIDERS,
  });
  return provider === undefined ? null : { ...body, provider };
}

function toPart(value: unknown): SuggestionPart | null {
  if (!isRecord(value)) {
    return null;
  }
  const { seq, understanding, sourceExcerpt, replaces, reason } = value;
  const kind = knownOption({ value: value.kind, options: PART_KINDS });
  if (
    !isPositiveInteger(seq) ||
    kind === undefined ||
    typeof understanding !== 'string' ||
    typeof sourceExcerpt !== 'string' ||
    !isCount(replaces) ||
    typeof reason !== 'string' ||
    typeof value.explained !== 'boolean' ||
    !isRecord(value.content)
  ) {
    return null;
  }
  return {
    seq,
    kind,
    understanding,
    sourceExcerpt,
    replaces,
    reason,
    explained: value.explained,
    content: value.content,
  };
}

function textOf(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

function textsOf(value: unknown): readonly string[] {
  return Array.isArray(value)
    ? value.filter((item) => typeof item === 'string')
    : [];
}

function toOperation(value: unknown): SuggestionOperation | null {
  if (!isRecord(value)) {
    return null;
  }
  const type = knownOption({
    value: value.type,
    options: SUGGESTION_OPERATION_TYPES,
  });
  if (type === undefined) {
    return null;
  }
  return {
    type,
    id: textOf(value.id),
    nodeId: textOf(value.nodeId),
    port: textOf(value.port),
    targetId: textOf(value.targetId),
    edgeId: textOf(value.edgeId),
    branchId: textOf(value.branchId),
    fieldId: textOf(value.fieldId),
    kind: textOf(value.kind),
    label: textOf(value.label),
    source: textOf(value.source),
    fieldType: textOf(value.fieldType),
    key: textOf(value.key),
    required: value.required === true,
    options: textsOf(value.options),
    dataNodeId: textOf(value.dataNodeId),
    dataKey: textOf(value.dataKey),
    operator: textOf(value.operator),
    value: textOf(value.value),
    assignee: textOf(value.assignee),
  };
}

function toQuestion(value: unknown): SuggestionQuestion | null {
  if (!isRecord(value) || !isFilledText(value.question)) {
    return null;
  }
  return {
    question: value.question,
    options: textsOf(value.options),
    nodeId: textOf(value.nodeId),
  };
}

interface KnownItems<T> {
  readonly value: unknown;
  readonly read: (item: unknown) => T | null;
}

function knownItems<T>({ value, read }: KnownItems<T>): readonly T[] {
  const items = Array.isArray(value) ? value : [];
  return items.map(read).filter((item): item is T => item !== null);
}

/** A proposta de uma parte; o item fora do contrato fica de fora, sem derrubar os demais. */
export function toPartContent(
  content: Readonly<Record<string, unknown>>,
): SuggestionPartContent {
  return {
    operations: knownItems({ value: content.operations, read: toOperation }),
    openQuestions: knownItems({
      value: content.openQuestions,
      read: toQuestion,
    }),
  };
}

function toUnguaranteed(value: unknown): UnguaranteedData | null {
  if (!isRecord(value)) {
    return null;
  }
  const { nodeId, branchId, dataNodeId, dataKey } = value;
  return isFilledText(nodeId) &&
    isFilledText(branchId) &&
    isFilledText(dataNodeId) &&
    isFilledText(dataKey)
    ? { nodeId, branchId, dataNodeId, dataKey }
    : null;
}

/** Os dados não garantidos de `proposal`; o item fora do contrato fica de fora, e sem proposta a lista é vazia. */
export function toUnguaranteedData(
  proposal: unknown,
): readonly UnguaranteedData[] {
  if (!isRecord(proposal)) {
    return [];
  }
  const { unguaranteedData } = proposal;
  return knownItems({ value: unguaranteedData, read: toUnguaranteed });
}

function toExampleValue(value: unknown): ProposedExampleValue | null {
  if (!isRecord(value)) {
    return null;
  }
  const { nodeId, dataKey, value: text } = value;
  return isFilledText(nodeId) &&
    isFilledText(dataKey) &&
    typeof text === 'string'
    ? { nodeId, dataKey, value: text }
    : null;
}

function toExample(value: unknown): ProposedExample | null {
  if (!isRecord(value)) {
    return null;
  }
  const values = knownItems({ value: value.values, read: toExampleValue });
  if (values.length === 0) {
    return null;
  }
  const { expectedBranchId } = value;
  return isFilledText(expectedBranchId)
    ? { values, expectedBranchId }
    : { values };
}

/** Os casos sugeridos de `proposal`; o item fora do contrato fica de fora. */
export function toExamples(proposal: unknown): readonly ProposedExample[] {
  if (!isRecord(proposal)) {
    return [];
  }
  return knownItems({ value: proposal.examples, read: toExample });
}

function proposalOf(proposal: unknown): SuggestionProposal {
  const unguaranteedData = toUnguaranteedData(proposal);
  const examples = toExamples(proposal);
  return examples.length === 0
    ? { unguaranteedData }
    : { unguaranteedData, examples };
}

export function toSuggestionState(value: unknown): SuggestionState | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  const status = knownOption({
    value: value.status,
    options: SUGGESTION_STATUSES,
  });
  return status === undefined ? null : { id: value.id, status };
}

type SuggestionProgressFields = Pick<
  SuggestionData,
  'stage' | 'stageTool' | 'revision' | 'deadline'
>;

// WHY: a etapa é informativa; valor desconhecido ou ausente não derruba a leitura que traz o desfecho.
function toProgress(value: Record<string, unknown>): SuggestionProgressFields {
  const stage = knownOption({ value: value.stage, options: SUGGESTION_STAGES });
  const stageTool = optionalText(value.stageTool);
  const deadline = optionalText(value.deadline);
  const { revision } = value;
  return {
    ...(stage === undefined ? {} : { stage }),
    ...(stageTool === undefined ? {} : { stageTool }),
    ...(isCount(revision) ? { revision } : {}),
    ...(deadline === undefined ? {} : { deadline }),
  };
}

export function toSuggestion(value: unknown): SuggestionData | null {
  const state = toSuggestionState(value);
  if (state === null || !isRecord(value)) {
    return null;
  }
  const { partial, testAnswer, proposal } = value;
  const parts = listOf(value.parts, toPart);
  if (
    typeof partial !== 'boolean' ||
    typeof testAnswer !== 'boolean' ||
    parts === null
  ) {
    return null;
  }
  const failure = optionalText(value.failure);
  const unknownData = optionalText(value.unknownData);
  return {
    ...state,
    partial,
    testAnswer,
    parts,
    ...toProgress(value),
    ...(failure === undefined ? {} : { failure }),
    ...(unknownData === undefined ? {} : { unknownData }),
    ...(isRecord(proposal) ? { proposal: proposalOf(proposal) } : {}),
  };
}

export function toCreatedId(value: unknown): { readonly id: string } | null {
  return isRecord(value) && isFilledText(value.id) ? { id: value.id } : null;
}

export function toOpenIds(value: unknown): readonly string[] | null {
  if (!isRecord(value)) {
    return null;
  }
  return listOf(value.items, (item) => toCreatedId(item)?.id ?? null);
}
