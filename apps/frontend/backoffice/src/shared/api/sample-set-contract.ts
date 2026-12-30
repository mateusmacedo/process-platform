import {
  isCount,
  isFilledText,
  isRecord,
  isTimestamp,
} from '@/shared/process/stored-values';

import { listOf } from './access-contract';
import type {
  SimulationAnswer,
  SimulationInput,
} from './process-simulation-contract';
import type { SimulationStart } from './process-simulation-start-contract';

/** O que um conjunto de exemplo guarda para repetir uma simulação. */
export interface SampleContent {
  readonly start?: SimulationStart;
  readonly input?: SimulationInput;
  readonly answers: readonly SimulationAnswer[];
}

export interface SampleSetSummary {
  readonly sampleSetId: string;
  readonly name: string;
  readonly author: string;
  readonly updatedAt: string;
  readonly expiresAt: string;
  readonly revision: number;
}

export interface SampleSetData extends SampleSetSummary, SampleContent {}

/** Lê o resumo de um conjunto; `null` quando falta um campo do contrato. */
export function toSampleSet(value: unknown): SampleSetSummary | null {
  if (!isRecord(value)) {
    return null;
  }
  const { sampleSetId, name, author, updatedAt, expiresAt, revision } = value;
  if (
    !isFilledText(sampleSetId) ||
    !isFilledText(name) ||
    !isFilledText(author) ||
    !isTimestamp(updatedAt) ||
    !isTimestamp(expiresAt) ||
    !isCount(revision)
  ) {
    return null;
  }
  return { sampleSetId, name, author, updatedAt, expiresAt, revision };
}

/** WHY: o serviço guarda o que o painel mandou sem interpretar, então os objetos voltam como foram. */
export function toSampleSetData(value: unknown): SampleSetData | null {
  const summary = toSampleSet(value);
  if (summary === null || !isRecord(value) || !Array.isArray(value.answers)) {
    return null;
  }
  const { start, input, answers } = value;
  return {
    ...summary,
    ...(isRecord(start) ? { start: start as unknown as SimulationStart } : {}),
    ...(isRecord(input) ? { input: input as SimulationInput } : {}),
    answers: answers as readonly SimulationAnswer[],
  };
}

export function toSampleSets(
  value: unknown,
): readonly SampleSetSummary[] | null {
  return isRecord(value) ? listOf(value.items, toSampleSet) : null;
}
