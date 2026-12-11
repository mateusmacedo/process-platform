import type {
  RunProcessData,
  RunStepData,
} from '@/shared/api/run-data-contract';
import { fieldKeys } from '@/shared/process/field-keys';
import type { DataValue, StepField, StepValues } from '@/shared/process/fields';
import type { DataEntry, StepRef } from '@/shared/process/step-marks';

import type { VersionStep } from './version-steps';

/** O que uma etapa deixou na execução, com o nome dela, pronto para a lista. */
export interface StepDataView {
  readonly stepRef: StepRef;
  readonly name: string;
  readonly entries: readonly DataEntry[];
}

/** Nome da etapa que ficou sem título no desenho. */
const UNNAMED_STEP = 'Etapa sem nome';

const DATE_ONLY = /^(\d{4})-(\d{2})-(\d{2})$/;

interface ValueTextParams {
  readonly value: DataValue;
  /** Campo que produziu o valor; a saída de subprocesso e a entrada não têm. */
  readonly field?: StepField;
}

/** O valor como a pessoa lê: a caixa vira "Sim" ou "Não" e a data, `DD/MM/AAAA`. */
function valueText({ value, field }: ValueTextParams): string {
  if (typeof value === 'boolean') {
    return value ? 'Sim' : 'Não';
  }
  const text = String(value);
  const date = field?.type === 'date' ? DATE_ONLY.exec(text) : null;
  if (date === null) {
    return text;
  }
  const [, year, month, day] = date;
  return `${day}/${month}/${year}`;
}

interface ValuesParams {
  readonly values: StepValues;
  readonly fields: readonly StepField[];
  /** Texto antes do nome do dado, como "Entrada: ". */
  readonly prefix?: string;
}

/** O campo de cada chave de dado, pela mesma regra de chave com que o `run` guarda os valores. */
function fieldsByKey(fields: readonly StepField[]): Map<string, StepField> {
  const keys = fieldKeys(fields);
  const byKey = new Map<string, StepField>();
  for (const field of fields) {
    const key = keys.get(field.id);
    if (key !== undefined) {
      byKey.set(key, field);
    }
  }
  return byKey;
}

/** Cada valor com o rótulo do campo que o produziu; sem o campo, a própria chave. */
function valueEntries({
  values,
  fields,
  prefix = '',
}: ValuesParams): DataEntry[] {
  const byKey = fieldsByKey(fields);
  const entries: DataEntry[] = [];
  for (const [key, value] of Object.entries(values)) {
    const field = byKey.get(key);
    entries.push({
      label: `${prefix}${field?.label || key}`,
      value: valueText({ value, field }),
    });
  }
  return entries;
}

interface StepEntriesParams {
  readonly stepData: RunStepData;
  readonly step?: VersionStep;
}

/** A entrada do subprocesso, os valores, o caminho seguido e a observação, nessa ordem. */
function stepEntries({ stepData, step }: StepEntriesParams): DataEntry[] {
  const entries = valueEntries({
    values: stepData.inputs,
    fields: [],
    prefix: 'Entrada: ',
  });
  entries.push(
    ...valueEntries({ values: stepData.values, fields: step?.fields ?? [] }),
  );
  if (stepData.exit !== null) {
    entries.push({ label: 'Caminho seguido', value: stepData.exit });
  }
  if (stepData.note !== null) {
    const label = step?.kind === 'approval' ? 'Parecer' : 'Observação';
    entries.push({ label, value: stepData.note });
  }
  return entries;
}

function nameOf(stepRef: StepRef, step: VersionStep | undefined): string {
  if (step === undefined) {
    return stepRef;
  }
  return step.label.trim() || UNNAMED_STEP;
}

export interface ProcessDataViewsParams {
  readonly data: RunProcessData;
  /** As etapas do desenho da versão; sem elas (a leitura falhou), o nome é o endereço e o rótulo é a chave. */
  readonly steps: ReadonlyMap<StepRef, VersionStep>;
}

/**
 * O que cada etapa deixou na execução, pronto para a lista e na ordem em que as etapas o deixaram: o nome da etapa e
 * os dados com o rótulo de cada campo. A etapa sem nenhum dado fica de fora.
 */
export function processDataViews({
  data,
  steps,
}: ProcessDataViewsParams): StepDataView[] {
  const views: StepDataView[] = [];
  for (const [stepRef, stepData] of data) {
    const step = steps.get(stepRef);
    const entries = stepEntries({ stepData, step });
    if (entries.length > 0) {
      views.push({ stepRef, name: nameOf(stepRef, step), entries });
    }
  }
  return views;
}
