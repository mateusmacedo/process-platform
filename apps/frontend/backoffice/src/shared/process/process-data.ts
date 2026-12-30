import type {
  RunProcessData,
  RunStepData,
} from '@/shared/api/run-data-contract';
import { UNCHECKED_MARK } from './field-check';
import { fieldKeys, subfieldKeys } from './field-keys';
import type { StepField, StepValue, StepValues } from './fields';
import { type FileReference, isFileReference } from './file-reference';
import {
  EXIT_LABEL,
  instanceDataLabels,
  writtenValues,
} from './repeated-step-data';
import type { DataEntry } from './step-marks';
import { isRecord } from './stored-values';
import { storedText, type ValueShape } from './value-text';
import type { VersionStep } from './version-steps';

/** O que uma etapa deixou na execução, com o nome dela, pronto para a lista. */
export interface StepDataView {
  readonly stepRef: string;
  readonly name: string;
  readonly entries: readonly DataEntry[];
}

/** Nome da etapa que ficou sem título no desenho. */
const UNNAMED_STEP = 'Etapa sem nome';

/** O valor é uma data ou uma lista delas: a lista de valores de datas ou, no resultado do "para cada", as de um campo. */
function holdsDates(field: StepField): boolean {
  return (
    field.type === 'date' ||
    (field.type === 'list' && field.itemType === 'date')
  );
}

/** O que o campo diz do valor dele; no grupo, os subcampos pela chave com que o `run` os guarda. */
function shapeOf(field: StepField): ValueShape {
  const subfields = field.fields ?? [];
  const keys = subfieldKeys(subfields);
  const members = new Map<string, ValueShape>();
  for (const subfield of subfields) {
    const key = keys.get(subfield.id);
    if (key !== undefined) {
      members.set(key, shapeOf(subfield));
    }
  }
  return { label: field.label, date: holdsDates(field), members };
}

export interface ValueTextParams {
  readonly value: StepValue;
  /** Campo que produziu o valor; a saída de subprocesso, a entrada e a carga de um evento não têm. */
  readonly field?: StepField;
}

/** O valor como a pessoa lê, com o tipo e os nomes que o campo dele dá. */
export function valueText({ value, field }: ValueTextParams): string {
  return storedText({ value, shape: field && shapeOf(field) });
}

interface ValuesParams {
  readonly values: StepValues;
  readonly fields: readonly StepField[];
  /** As chaves dos campos guardados sem a conferência na API. */
  readonly uncheckedFields?: readonly string[];
  /** Texto antes do nome do dado, como "Entrada: ". */
  readonly prefix?: string;
  /** O nome do dado que não vem de um campo, pela chave. */
  readonly labels?: ReadonlyMap<string, string>;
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

/** Os arquivos de um valor: o do campo, o de cada item do "para cada" ou o de cada célula de um grupo. */
function filesOf(value: StepValue): FileReference[] {
  if (isFileReference(value)) {
    return [value];
  }
  if (!Array.isArray(value)) {
    return [];
  }
  const files: FileReference[] = [];
  for (const item of value) {
    if (isFileReference(item)) {
      files.push(item);
    } else if (isRecord(item)) {
      files.push(...Object.values(item).filter(isFileReference));
    }
  }
  return files;
}

interface MarkParams {
  readonly key: string;
  readonly field?: StepField;
  readonly unchecked: readonly string[];
}

/** A marca do campo guardado sem conferência: a do campo inteiro, ou a que nomeia as células de um grupo. */
function uncheckedMark({
  key,
  field,
  unchecked,
}: MarkParams): string | undefined {
  if (unchecked.includes(key)) {
    return UNCHECKED_MARK;
  }
  const cells: string[] = [];
  for (const address of unchecked) {
    const [group, row, sub] = address.split('/');
    if (row === undefined || (group !== key && group !== field?.id)) {
      continue;
    }
    const subfield = field?.fields?.find((one) => one.id === sub);
    cells.push(`linha ${row}, ${subfield?.label ?? sub}`);
  }
  return cells.length > 0
    ? `${UNCHECKED_MARK}: ${cells.join('; ')}`
    : undefined;
}

/** Cada valor com o rótulo do campo que o produziu; sem o campo, o nome dado ou a própria chave. */
function valueEntries({
  values,
  fields,
  uncheckedFields = [],
  prefix = '',
  labels,
}: ValuesParams): DataEntry[] {
  const byKey = fieldsByKey(fields);
  const entries: DataEntry[] = [];
  for (const [key, value] of Object.entries(values)) {
    const field = byKey.get(key);
    const files = filesOf(value);
    const mark = uncheckedMark({ key, field, unchecked: uncheckedFields });
    entries.push({
      label: `${prefix}${field?.label || labels?.get(key) || key}`,
      value: valueText({ value, field }),
      ...(files.length > 0 ? { files } : {}),
      ...(mark === undefined ? {} : { mark }),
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
  const noteLabel = step?.kind === 'approval' ? 'Parecer' : 'Observação';
  const entries = valueEntries({
    values: stepData.inputs,
    fields: [],
    prefix: 'Entrada: ',
  });
  entries.push(
    ...valueEntries({
      values: writtenValues(stepData.values),
      fields: step?.fields ?? [],
      uncheckedFields: stepData.uncheckedFields,
      labels: instanceDataLabels(noteLabel),
    }),
  );
  if (stepData.exit !== null) {
    entries.push({ label: EXIT_LABEL, value: stepData.exit });
  }
  if (stepData.note !== null) {
    entries.push({ label: noteLabel, value: stepData.note });
  }
  return entries;
}

function nameOf(stepRef: string, step: VersionStep | undefined): string {
  if (step === undefined) {
    return stepRef;
  }
  return step.label.trim() || UNNAMED_STEP;
}

export interface ProcessDataViewsParams {
  readonly data: RunProcessData;
  /** As etapas do desenho da versão; sem elas (a leitura falhou), o nome é o endereço e o rótulo é a chave. */
  readonly steps: ReadonlyMap<string, VersionStep>;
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
