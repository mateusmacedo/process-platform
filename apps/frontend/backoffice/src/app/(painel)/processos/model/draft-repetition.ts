import { isRecord, type UnknownRecord } from '@/shared/process/stored-values';

import { ABSENT, DROPPED, isNumber, type Reading } from './draft-reading';
import {
  isRepetitionMode,
  isRepetitionSourceKind,
  type RepetitionSource,
  type StepRepetition,
} from './repetition';

function isText(value: unknown): value is string {
  return typeof value === 'string';
}

function readSource(raw: UnknownRecord): RepetitionSource | undefined {
  const { kind, expression } = raw;
  if (!isRepetitionSourceKind(kind)) {
    return undefined;
  }
  return kind !== 'candidates' && isText(expression)
    ? { kind, expression }
    : { kind };
}

/** Quantos campos escritos o objeto tem, para dizer se a leitura deixou algum de fora. */
function written(value: object): number {
  return Object.values(value).filter((each) => each !== undefined).length;
}

/**
 * A repetição da etapa lida de um rascunho. Sem modo ou origem conhecidos, ela sai inteira; do resto, sai só o que não
 * serve: o teto que não é número ou que acompanha "uma de cada vez" e a expressão da repetição por candidato.
 *
 * NOTE: o teto fora da faixa e a expressão em branco ficam, para a validação do serviço apontar.
 */
export function readRepetition(value: unknown): Reading<StepRepetition> {
  if (value === undefined) {
    return ABSENT;
  }
  if (!isRecord(value) || !isRepetitionMode(value.mode)) {
    return DROPPED;
  }
  if (!isRecord(value.source)) {
    return DROPPED;
  }
  const source = readSource(value.source);
  if (source === undefined) {
    return DROPPED;
  }
  const { mode, maxConcurrency, completionCondition } = value;
  const repetition: StepRepetition = {
    mode,
    ...(mode === 'parallel' && isNumber(maxConcurrency)
      ? { maxConcurrency }
      : {}),
    source,
    ...(isText(completionCondition) ? { completionCondition } : {}),
  };
  const adjusted =
    written(repetition) !== written(value) ||
    written(source) !== written(value.source);
  return { value: repetition, adjusted };
}
