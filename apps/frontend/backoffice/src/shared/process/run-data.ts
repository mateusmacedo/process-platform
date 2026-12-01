import type { StepRef } from './plan';
import { isRecord, optionalText } from './stored-values';

/** Valor que uma etapa produz: texto (a data vai como `AAAA-MM-DD`), número ou caixa marcada. */
export type DataValue = string | number | boolean;

/** Valores pela chave. O que não tem valor fica ausente, nunca `null`. */
export type StepValues = Readonly<Record<string, DataValue>>;

/** O que uma etapa deixou na execução para as seguintes usarem. */
export interface StepData {
  /** Valores dos campos da etapa ou, no subprocesso, das saídas declaradas. */
  readonly values: StepValues;
  /** Nome da saída por onde a etapa seguiu, quando ela escolhe um caminho. */
  readonly exit?: string;
  /** Observação de quem agiu, como o parecer da aprovação. */
  readonly note?: string;
  /** Entradas que o subprocesso recebeu ao começar. */
  readonly inputs?: StepValues;
}

/**
 * Dados da execução, pelo endereço da etapa. Ficam fora do log, que é podado: é daqui que as etapas seguintes leem
 * o que as anteriores produziram. A etapa que roda de novo substitui o que tinha deixado.
 */
export type RunData = Readonly<Record<StepRef, StepData>>;

export const NO_VALUES: StepValues = {};

function isDataValue(value: unknown): value is DataValue {
  if (typeof value === 'number') {
    return Number.isFinite(value);
  }
  return typeof value === 'string' || typeof value === 'boolean';
}

/** Valores lidos do armazenamento; o que não é texto, número finito nem caixa é descartado. */
export function parseValues(value: unknown): StepValues {
  if (!isRecord(value)) {
    return NO_VALUES;
  }
  const values: Record<string, DataValue> = {};
  for (const [key, item] of Object.entries(value)) {
    if (isDataValue(item)) {
      values[key] = item;
    }
  }
  return values;
}

function toStepData(value: unknown): StepData | undefined {
  if (!isRecord(value)) {
    return undefined;
  }
  const inputs = parseValues(value.inputs);
  return {
    values: parseValues(value.values),
    exit: optionalText(value.exit),
    note: optionalText(value.note),
    inputs: Object.keys(inputs).length > 0 ? inputs : undefined,
  };
}

/** Dados da execução lidos do armazenamento; `undefined` quando não há nenhum legível. */
export function parseRunData(value: unknown): RunData | undefined {
  if (!isRecord(value)) {
    return undefined;
  }
  const data: Record<StepRef, StepData> = {};
  for (const [stepRef, item] of Object.entries(value)) {
    const stepData = toStepData(item);
    if (stepData !== undefined) {
      data[stepRef] = stepData;
    }
  }
  return Object.keys(data).length > 0 ? data : undefined;
}

export interface StepDataParams {
  readonly data: RunData;
  readonly stepRef: StepRef;
  readonly stepData: StepData;
}

/** Dados com o que a etapa deixou, no lugar do que ela tinha deixado antes. */
export function withStepData(params: StepDataParams): RunData {
  const { data, stepRef, stepData } = params;
  return { ...data, [stepRef]: stepData };
}
