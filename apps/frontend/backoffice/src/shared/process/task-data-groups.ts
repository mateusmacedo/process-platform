import type {
  ProcessDataField,
  TaskProcessData,
} from '@/shared/api/task-process-data-contract';

import { subfieldKeys } from './field-keys';
import type { DataRow, StepField, StepValue } from './fields';
import { valueText } from './process-data';
import type { StepFact } from './step-facts';
import { isDataRow } from './stored-values';
import { NO_VALUE_TEXT } from './value-text';

/** O que uma etapa anterior, ou a entrada do subprocesso, deixou para quem decide. */
export interface TaskDataGroup {
  readonly id: string;
  readonly name: string;
  readonly entries: readonly StepFact[];
}

/** NOTE: a barra no começo não existe em nenhum endereço de etapa. */
const INPUTS_ID = '/entrada';
const INPUTS_NAME = 'Entrada do subprocesso';

type FieldShape = Pick<ProcessDataField, 'id' | 'label' | 'type' | 'itemType'>;

function stepFieldOf({ id, label, type, itemType }: FieldShape): StepField {
  return { id, label, type, itemType, required: false };
}

interface KeyedRowParams {
  readonly row: DataRow;
  readonly keys: ReadonlyMap<string, string>;
}

function keyedRow({ row, keys }: KeyedRowParams): DataRow {
  const keyed: Record<string, DataRow[string]> = {};
  for (const [id, cell] of Object.entries(row)) {
    keyed[keys.get(id) ?? id] = cell;
  }
  return keyed;
}

interface KeyedValueParams {
  readonly value: StepValue;
  readonly subfields: readonly StepField[];
}

/**
 * O valor com as linhas do grupo pela chave do subcampo.
 *
 * WHY: o `task` devolve cada linha pelo id do subcampo, e o texto do grupo a lê pela chave, como o `run` a guarda.
 */
function keyedValue({ value, subfields }: KeyedValueParams): StepValue {
  if (!Array.isArray(value)) {
    return value;
  }
  const keys = subfieldKeys(subfields);
  const rows: DataRow[] = [];
  for (const item of value) {
    if (isDataRow(item)) {
      rows.push(keyedRow({ row: item, keys }));
    }
  }
  return rows.length > 0 ? rows : value;
}

function factOf(source: ProcessDataField): StepFact {
  const subfields = (source.fields ?? []).map(stepFieldOf);
  const field: StepField = { ...stepFieldOf(source), fields: subfields };
  const value =
    source.type === 'group'
      ? keyedValue({ value: source.value, subfields })
      : source.value;
  return {
    id: source.id,
    label: source.label,
    value: valueText({ value, field }) || NO_VALUE_TEXT,
  };
}

/**
 * Os dados do processo agrupados por etapa, da mais recente à mais antiga, e a entrada do subprocesso por último. A
 * etapa que ficou sem nenhum campo, porque os dela foram cortados, não aparece.
 */
export function taskDataGroups(
  data: TaskProcessData,
): readonly TaskDataGroup[] {
  const groups: TaskDataGroup[] = [];
  for (const { step, name, fields } of data.steps) {
    groups.unshift({ id: step, name, entries: fields.map(factOf) });
  }
  groups.push({
    id: INPUTS_ID,
    name: INPUTS_NAME,
    entries: data.inputs.map(factOf),
  });
  return groups.filter((group) => group.entries.length > 0);
}
