import type { DataValue, StepValues } from '@/shared/process/fields';
import type { StepRef } from '@/shared/process/step-marks';
import { isFilledText, isRecord } from '@/shared/process/stored-values';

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
}

/** Os dados do processo, pelo endereço da etapa, na ordem em que as etapas os deixaram. */
export type RunProcessData = ReadonlyMap<StepRef, RunStepData>;

function isDataValue(value: unknown): value is DataValue {
  return (
    typeof value === 'string' ||
    typeof value === 'number' ||
    typeof value === 'boolean'
  );
}

function valuesOf(value: unknown): StepValues {
  const values: Record<string, DataValue> = {};
  if (!isRecord(value)) {
    return values;
  }
  for (const [key, stored] of Object.entries(value)) {
    if (isDataValue(stored)) {
      values[key] = stored;
    }
  }
  return values;
}

function textOrNull(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

function toStepData(value: unknown): RunStepData | null {
  if (!isRecord(value)) {
    return null;
  }
  return {
    values: valuesOf(value.values),
    exit: textOrNull(value.exit),
    note: textOrNull(value.note),
    inputs: valuesOf(value.inputs),
  };
}

/**
 * Lê os dados do processo que o `run` devolve na execução (`data`), na forma do `data` da simulação. `null` quando o
 * campo falta (a execução gravada antes dele, ou antes do primeiro passo do workflow); a etapa fora do formato e o
 * valor que não é texto, número nem marca ficam de fora.
 */
export function toRunProcessData(value: unknown): RunProcessData | null {
  if (!isRecord(value)) {
    return null;
  }
  const data = new Map<StepRef, RunStepData>();
  for (const [stepRef, stored] of Object.entries(value)) {
    const stepData = toStepData(stored);
    if (stepRef.trim() !== '' && stepData !== null) {
      data.set(stepRef, stepData);
    }
  }
  return data;
}
