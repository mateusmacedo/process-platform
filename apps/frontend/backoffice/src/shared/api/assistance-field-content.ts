import { isRecord } from '@/shared/process/stored-values';

import type { SuggestionPart } from './assistance-contract';

/** O que o painel lê das partes de um `fillField`. */
export interface FieldContent {
  readonly excerpts: readonly string[];
  /** Vazio quando as fontes não sustentam um valor. */
  readonly value: string;
  readonly limitations: readonly string[];
}

function textsOf(value: unknown): readonly string[] {
  return Array.isArray(value)
    ? value.filter((item): item is string => typeof item === 'string')
    : [];
}

function explanationOf(part: SuggestionPart): Record<string, unknown> | null {
  const { explanation } = part.content;
  return part.kind === 'explanation' && isRecord(explanation)
    ? explanation
    : null;
}

export function fieldContentOf(parts: readonly SuggestionPart[]): FieldContent {
  const excerpts: string[] = [];
  const limitations: string[] = [];
  let value = '';
  for (const part of parts) {
    if (part.sourceExcerpt !== '') {
      excerpts.push(part.sourceExcerpt);
    }
    const explanation = explanationOf(part);
    if (explanation === null) {
      continue;
    }
    limitations.push(...textsOf(explanation.limitations));
    const suggested = explanation.fieldSuggestion;
    if (isRecord(suggested) && typeof suggested.value === 'string') {
      value = suggested.value;
    }
  }
  return { excerpts, value, limitations };
}
