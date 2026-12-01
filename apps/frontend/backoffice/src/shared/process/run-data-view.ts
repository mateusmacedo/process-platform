import { allPlaces, type Place } from './engine-places';
import { fieldKey, type StepField } from './fields';
import type { ProcessPlan, StepRef } from './plan';
import type { DataValue, RunData, StepData, StepValues } from './run-data';

/** Um dado de uma etapa, pronto para leitura. */
export interface DataEntry {
  readonly label: string;
  readonly value: string;
}

/** O que uma etapa deixou na execução, com o nome dela. */
export interface StepDataView {
  readonly stepRef: StepRef;
  readonly name: string;
  readonly entries: readonly DataEntry[];
}

const DATE_ONLY = /^(\d{4})-(\d{2})-(\d{2})$/;

/** Nome da etapa que ficou sem título. */
const UNNAMED_STEP = 'Etapa sem nome';

interface ValueTextParams {
  readonly value: DataValue;
  /** Campo que produziu o valor; a saída de subprocesso e a entrada não têm. */
  readonly field?: StepField;
}

/** O valor como a pessoa lê: a caixa vira "Sim" ou "Não" e a data, `DD/MM/AAAA`. */
function valueText(params: ValueTextParams): string {
  const { value, field } = params;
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

function valueEntries(params: ValuesParams): DataEntry[] {
  const { values, fields, prefix = '' } = params;
  const entries: DataEntry[] = [];
  for (const [key, value] of Object.entries(values)) {
    const field = fields.find((candidate) => fieldKey(candidate) === key);
    entries.push({
      label: `${prefix}${field?.label ?? key}`,
      value: valueText({ value, field }),
    });
  }
  return entries;
}

interface StepEntriesParams {
  readonly place: Place;
  readonly stepData: StepData;
}

function stepEntries(params: StepEntriesParams): DataEntry[] {
  const { place, stepData } = params;
  const fields = place.step.fields ?? [];
  const entries = valueEntries({
    values: stepData.inputs ?? {},
    fields: [],
    prefix: 'Entrada: ',
  });
  entries.push(...valueEntries({ values: stepData.values, fields }));
  if (stepData.exit !== undefined) {
    entries.push({ label: 'Caminho seguido', value: stepData.exit });
  }
  if (stepData.note !== undefined) {
    const label = place.step.kind === 'approval' ? 'Parecer' : 'Observação';
    entries.push({ label, value: stepData.note });
  }
  return entries;
}

export interface RunDataViewsParams {
  readonly plan: ProcessPlan;
  readonly data: RunData;
}

/**
 * O que cada etapa deixou na execução, pronto para a tela e na ordem do roteiro; a etapa sem nenhum dado fica de
 * fora.
 */
export function runDataViews(params: RunDataViewsParams): StepDataView[] {
  const { plan, data } = params;
  const views: StepDataView[] = [];
  for (const place of allPlaces(plan)) {
    const stepData = data[place.stepRef];
    if (stepData === undefined) {
      continue;
    }
    const entries = stepEntries({ place, stepData });
    if (entries.length > 0) {
      views.push({
        stepRef: place.stepRef,
        name: place.step.label.trim() || UNNAMED_STEP,
        entries,
      });
    }
  }
  return views;
}
