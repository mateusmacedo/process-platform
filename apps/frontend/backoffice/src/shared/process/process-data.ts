import type {
  RunProcessData,
  RunStepData,
} from '@/shared/api/run-data-contract';
import { UNCHECKED_MARK } from './field-check';
import { fieldKeys, subfieldKeys } from './field-keys';
import type {
  DataRow,
  ResultItem,
  StepField,
  StepValue,
  StepValues,
} from './fields';
import { type FileReference, isFileReference } from './file-reference';
import { rowsText } from './group-rows';
import type { DataEntry } from './step-marks';
import { isDataRow } from './stored-values';

import type { VersionStep } from './version-steps';

/** O que uma etapa deixou na execução, com o nome dela, pronto para a lista. */
export interface StepDataView {
  readonly stepRef: string;
  readonly name: string;
  readonly entries: readonly DataEntry[];
}

/** Nome da etapa que ficou sem título no desenho. */
const UNNAMED_STEP = 'Etapa sem nome';

const DATE_ONLY = /^(\d{4})-(\d{2})-(\d{2})$/;
const ITEM_SEPARATOR = ', ';
const CHECKED_TEXT = 'Sim';
const UNCHECKED_TEXT = 'Não';
/** A posição de um item do "para cada" que ficou sem o valor do campo. */
const NO_VALUE_TEXT = '—';

interface ItemTextParams {
  readonly item: ResultItem;
  /** O item é uma data, guardada como `AAAA-MM-DD`. */
  readonly date: boolean;
}

/** Um valor como a pessoa lê: a marca vira "Sim" ou "Não", a data, `DD/MM/AAAA`, e o item sem valor, um travessão. */
function itemText({ item, date }: ItemTextParams): string {
  if (item === null) {
    return NO_VALUE_TEXT;
  }
  if (isFileReference(item)) {
    return item.name;
  }
  if (typeof item === 'boolean') {
    return item ? CHECKED_TEXT : UNCHECKED_TEXT;
  }
  const text = String(item);
  const parts = date ? DATE_ONLY.exec(text) : null;
  if (parts === null) {
    return text;
  }
  const [, year, month, day] = parts;
  return `${day}/${month}/${year}`;
}

/** Os itens são datas: os da lista de valores de datas ou, no resultado do "para cada", os de um campo de data. */
function holdsDates(field: StepField | undefined): boolean {
  if (field === undefined) {
    return false;
  }
  return (
    field.type === 'date' ||
    (field.type === 'list' && field.itemType === 'date')
  );
}

interface RowTextParams {
  readonly row: DataRow;
  /** Os subcampos do grupo; sem eles, vale a chave. */
  readonly subfields: readonly StepField[];
}

/** Uma linha de um grupo, na ordem dos subcampos: `Nome: Ana, Documento: 111`. */
function rowText({ row, subfields }: RowTextParams): string {
  const order = [...subfieldKeys(subfields).values()];
  const position = (key: string) => {
    const found = order.indexOf(key);
    return found === -1 ? order.length : found;
  };
  const cells = Object.entries(row);
  cells.sort(([left], [right]) => position(left) - position(right));
  const texts: string[] = [];
  for (const [key, cell] of cells) {
    const sub = subfields[position(key)];
    const text = itemText({ item: cell, date: holdsDates(sub) });
    texts.push(`${sub?.label ?? key}: ${text}`);
  }
  return texts.join(ITEM_SEPARATOR);
}

/** O valor é a lista de linhas de um grupo, e não a de itens. */
function isRows(value: StepValue): value is readonly DataRow[] {
  return (
    Array.isArray(value) &&
    value.some((item) => !isFileReference(item) && isDataRow(item))
  );
}

interface ValueTextParams {
  readonly value: StepValue;
  /** Campo que produziu o valor; a saída de subprocesso e a entrada não têm. */
  readonly field?: StepField;
}

/**
 * O valor como a pessoa lê: a caixa vira "Sim" ou "Não", a data, `DD/MM/AAAA`, e a lista (a de valores ou o resultado
 * do "para cada"), os itens separados por vírgula, como a trilha da simulação mostra; o grupo, uma linha por linha.
 */
function valueText({ value, field }: ValueTextParams): string {
  if (typeof value === 'boolean') {
    return itemText({ item: value, date: false });
  }
  if (isFileReference(value)) {
    return value.name;
  }
  if (typeof value === 'string' || typeof value === 'number') {
    return itemText({ item: value, date: field?.type === 'date' });
  }
  if (isRows(value)) {
    const subfields = field?.fields ?? [];
    return rowsText(value.map((row) => rowText({ row, subfields })));
  }
  const date = holdsDates(field);
  const texts: string[] = [];
  for (const item of value) {
    texts.push(itemText({ item, date }));
  }
  return texts.join(ITEM_SEPARATOR);
}

interface ValuesParams {
  readonly values: StepValues;
  readonly fields: readonly StepField[];
  /** As chaves dos campos guardados sem a conferência na API. */
  readonly uncheckedFields?: readonly string[];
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

/** Os arquivos de um valor: o do campo ou, no "para cada", o de cada item que o tem. */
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
    }
  }
  return files;
}

/** Cada valor com o rótulo do campo que o produziu; sem o campo, a própria chave. */
function valueEntries({
  values,
  fields,
  uncheckedFields = [],
  prefix = '',
}: ValuesParams): DataEntry[] {
  const byKey = fieldsByKey(fields);
  const entries: DataEntry[] = [];
  for (const [key, value] of Object.entries(values)) {
    const field = byKey.get(key);
    const files = filesOf(value);
    entries.push({
      label: `${prefix}${field?.label || key}`,
      value: valueText({ value, field }),
      ...(files.length > 0 ? { files } : {}),
      ...(uncheckedFields.includes(key) ? { mark: UNCHECKED_MARK } : {}),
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
    ...valueEntries({
      values: stepData.values,
      fields: step?.fields ?? [],
      uncheckedFields: stepData.uncheckedFields,
    }),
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
