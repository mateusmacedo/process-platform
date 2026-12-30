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
  SUGGESTION_STAGES,
  SUGGESTION_STATUSES,
  type SuggestionData,
  type SuggestionPart,
  type SuggestionState,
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
  const { partial, testAnswer } = value;
  const parts = listOf(value.parts, toPart);
  if (
    typeof partial !== 'boolean' ||
    typeof testAnswer !== 'boolean' ||
    parts === null
  ) {
    return null;
  }
  const failure = optionalText(value.failure);
  return {
    ...state,
    partial,
    testAnswer,
    parts,
    ...toProgress(value),
    ...(failure === undefined ? {} : { failure }),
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
