import {
  isFilledText,
  isRecord,
  knownOption,
} from '@/shared/process/stored-values';

export const CHECK_RESULTS = ['accepted', 'refused', 'unavailable'] as const;

export type CheckResult = (typeof CHECK_RESULTS)[number];

/** O veredito da conferência de um valor; a mensagem só vem na recusa, com o texto de quem desenhou o campo. */
export interface FieldCheckVerdict {
  readonly result: CheckResult;
  readonly message: string | null;
}

/** Lê o veredito do `task`; `null` quando ele sai do formato. */
export function toFieldCheckVerdict(value: unknown): FieldCheckVerdict | null {
  if (!isRecord(value)) {
    return null;
  }
  const result = knownOption({ value: value.result, options: CHECK_RESULTS });
  if (result === undefined) {
    return null;
  }
  return {
    result,
    message: isFilledText(value.message) ? value.message : null,
  };
}
