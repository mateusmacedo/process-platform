import type {
  ResultItem,
  StepValue,
  StepValues,
} from '@/shared/process/fields';
import { isFileReference } from '@/shared/process/file-reference';
import {
  isDataItem,
  isFilledText,
  isRecord,
  isStructuredObject,
} from '@/shared/process/stored-values';

/**
 * O que uma etapa deixou para as seguintes lerem, como o `run` devolve em `data`: os valores pela chave do dado (os
 * campos ou, no subprocesso, as saídas declaradas), o nome da saída seguida, a observação de quem agiu e as entradas
 * que o subprocesso recebeu.
 */
export interface RunStepData {
  readonly values: StepValues;
  readonly exit: string | null;
  readonly note: string | null;
  readonly inputs: StepValues;
  /** As chaves dos campos que a etapa guardou sem a conferência na API; ausente quando não há nenhum. */
  readonly uncheckedFields?: readonly string[];
}

/** Os dados do processo, pelo endereço da etapa, na ordem em que as etapas os deixaram. */
export type RunProcessData = ReadonlyMap<string, RunStepData>;

/** Um item de lista: o de uma lista de valores ou, no resultado do "para cada", também a marca e o item sem valor. */
function isResultItem(value: unknown): value is ResultItem {
  return (
    isDataItem(value) ||
    typeof value === 'boolean' ||
    value === null ||
    isFileReference(value)
  );
}

function isStepValue(value: unknown): value is StepValue {
  if (Array.isArray(value)) {
    return value.every(isResultItem) || value.every(isStructuredObject);
  }
  return (
    isDataItem(value) || typeof value === 'boolean' || isStructuredObject(value)
  );
}

function valuesOf(value: unknown): StepValues {
  const values: Record<string, StepValue> = {};
  if (!isRecord(value)) {
    return values;
  }
  for (const [key, stored] of Object.entries(value)) {
    if (isStepValue(stored)) {
      values[key] = stored;
    }
  }
  return values;
}

function textOrNull(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

function filledTexts(value: unknown): readonly string[] {
  return Array.isArray(value) ? value.filter(isFilledText) : [];
}

function toStepData(value: unknown): RunStepData | null {
  if (!isRecord(value)) {
    return null;
  }
  const uncheckedFields = filledTexts(value.uncheckedFields);
  return {
    values: valuesOf(value.values),
    exit: textOrNull(value.exit),
    note: textOrNull(value.note),
    inputs: valuesOf(value.inputs),
    ...(uncheckedFields.length > 0 ? { uncheckedFields } : {}),
  };
}

/**
 * Lê os dados do processo que o `run` devolve na execução (`data`), na forma do `data` da simulação. `null` quando o
 * campo falta (a execução gravada antes dele, ou antes do primeiro passo do workflow); a etapa fora do formato e o
 * valor que não é texto, número, marca, arquivo, objeto nem lista de um deles (no resultado do "para cada", também com
 * `null`) ficam de fora, como o objeto vazio e a lista que mistura objetos e valores.
 */
export function toRunProcessData(value: unknown): RunProcessData | null {
  if (!isRecord(value)) {
    return null;
  }
  const data = new Map<string, RunStepData>();
  for (const [stepRef, stored] of Object.entries(value)) {
    const stepData = toStepData(stored);
    if (stepRef.trim() !== '' && stepData !== null) {
      data.set(stepRef, stepData);
    }
  }
  return data;
}
