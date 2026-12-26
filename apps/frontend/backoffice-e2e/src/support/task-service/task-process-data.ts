import type {
  DataRow,
  FieldRecord,
  JsonObject,
  StepDataRecord,
  StepValue,
  SubfieldRecord,
} from '../execution/records';
import { EXIT_KEY, NOTE_KEY } from '../execution/repetition-answers';
import { fieldDataKeys } from '../execution/step-data';
import { stepFormOf, stepNameOf } from '../execution/step-forms';
import { nodeAt, type StepFormParams } from '../execution/step-graph';
import type { TaskInWorld } from '../execution/task-candidates';
import { isFileReference } from '../execution/task-files';
import { documentOf } from '../execution/task-opening';
import { capturedFieldsOf } from './structured-fields';
import { isBriefed } from './task-brief';
import { taskContextOf } from './task-context';

const STEP_REF_SEPARATOR = '/';

/** Os blocos em que uma pessoa preenche campos; nos outros, o dado só tem a própria chave como nome. */
const FORM_KINDS = new Set(['task', 'human-task', 'approval', 'for-each']);

const APPROVAL = 'approval';

/** Os dados que o motor preenche, e não um campo: na etapa que se repete, eles vêm entre os valores. */
const ENGINE_KEYS = new Set([EXIT_KEY, NOTE_KEY]);

/** O endereço do subprocesso em que a etapa está; vazio na raiz do processo. */
function scopeOf(step: string): string {
  const end = step.lastIndexOf(STEP_REF_SEPARATOR);
  return end === -1 ? '' : step.slice(0, end);
}

/** O arquivo aparece só pelo nome, sozinho ou em cada item do "para cada"; o resto passa como está. */
function shownValue(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(shownValue);
  }
  return isFileReference(value) ? value.name : value;
}

interface KeyedValue {
  readonly key: string;
  readonly value: StepValue;
}

function hasNumbers(items: readonly unknown[]): boolean {
  return items.some((item) => typeof item === 'number');
}

/** O dado sem campo no desenho: a chave o nomeia, e o valor diz o tipo. */
function keyedFieldOf({ key, value }: KeyedValue): JsonObject {
  const named = { id: key, label: key };
  if (typeof value === 'boolean') {
    return { ...named, type: 'checkbox', value };
  }
  if (typeof value === 'number') {
    return { ...named, type: 'number', value };
  }
  if (Array.isArray(value)) {
    const itemType = hasNumbers(value) ? 'number' : 'text';
    return { ...named, type: 'list', itemType, value: [...value] };
  }
  return { ...named, type: 'text', value: shownValue(value) };
}

/** A chave de cada subcampo, pelo id dele, como o motor simulado guarda as linhas. */
function subfieldKeys(
  subfields: readonly SubfieldRecord[],
): Map<string, string> {
  const fields: FieldRecord[] = [];
  for (const subfield of subfields) {
    fields.push({ ...subfield, options: subfield.options ?? [] });
  }
  return fieldDataKeys(fields);
}

interface GroupRows {
  readonly subfields: readonly SubfieldRecord[];
  readonly rows: readonly DataRow[];
}

/** As linhas do grupo com o id do subcampo no lugar da chave dele; a célula sem valor falta. */
function rowsById({ subfields, rows }: GroupRows): JsonObject[] {
  const keys = subfieldKeys(subfields);
  const shown: JsonObject[] = [];
  for (const row of rows) {
    let cells: JsonObject = {};
    for (const [id, key] of keys) {
      if (row[key] !== undefined) {
        cells = { ...cells, [id]: row[key] };
      }
    }
    shown.push(cells);
  }
  return shown;
}

interface DrawnValue {
  readonly field: FieldRecord;
  readonly value: StepValue;
}

function drawnFieldOf({ field, value }: DrawnValue): JsonObject {
  const { id, label, type, itemType, fields: subfields } = field;
  if (subfields !== undefined) {
    return {
      id,
      label,
      type,
      fields: subfields.map((subfield) => ({
        id: subfield.id,
        label: subfield.label,
        type: subfield.type,
      })),
      value: rowsById({ subfields, rows: value as readonly DataRow[] }),
    };
  }
  const typed = itemType === undefined ? { type } : { type, itemType };
  return { id, label, ...typed, value: shownValue(value) };
}

interface EngineValue {
  readonly kind: string;
  readonly key: string;
  readonly value: unknown;
}

/** A saída seguida ou a observação, com o nome que o `task` lhe dá; na etapa que se repete, uma lista por instância. */
function engineFieldOf({ kind, key, value }: EngineValue): JsonObject {
  const note = kind === APPROVAL ? 'Parecer' : 'Observação';
  const label = key === EXIT_KEY ? 'Caminho seguido' : note;
  return { id: key, label, type: 'text', value };
}

/** O dado da etapa que se repete que nenhuma instância preencheu, que o `task` não mostra. */
function isEmptyColumn(value: unknown): boolean {
  return (
    Array.isArray(value) &&
    value.length > 0 &&
    value.every((item) => item === null)
  );
}

interface LeftValue extends KeyedValue {
  readonly kind: string;
  /** O campo do desenho; sem ele, o dado é do motor ou só tem a chave. */
  readonly field: FieldRecord | undefined;
}

function leftFieldOf({ kind, field, key, value }: LeftValue): JsonObject {
  if (field !== undefined) {
    return drawnFieldOf({ field, value });
  }
  return ENGINE_KEYS.has(key)
    ? engineFieldOf({ kind, key, value })
    : keyedFieldOf({ key, value });
}

interface StepLeft extends StepFormParams {
  readonly left: StepDataRecord;
}

/** Os campos que a etapa deixou, na ordem dos dados, com a saída seguida e a observação no fim. */
function fieldsLeft({ document, step, left }: StepLeft): JsonObject[] {
  const kind = nodeAt({ document, step }).node.type;
  const drawn = FORM_KINDS.has(kind)
    ? stepFormOf({ document, step }).fields
    : [];
  const byKey = new Map<string, FieldRecord>();
  const keys = fieldDataKeys(drawn);
  for (const field of drawn) {
    byKey.set(keys.get(field.id) ?? field.id, field);
  }
  const fields: JsonObject[] = [];
  for (const [key, value] of Object.entries(left.values)) {
    if (!isEmptyColumn(value)) {
      fields.push(leftFieldOf({ kind, field: byKey.get(key), key, value }));
    }
  }
  if (left.exit !== null) {
    fields.push(engineFieldOf({ kind, key: EXIT_KEY, value: left.exit }));
  }
  if (left.note !== null && left.note !== '') {
    fields.push(engineFieldOf({ kind, key: NOTE_KEY, value: left.note }));
  }
  return fields;
}

/** As entradas do subprocesso em que a etapa está; nenhuma na raiz. */
function inputsOf({ world, task }: TaskInWorld): JsonObject[] {
  const owner = world.run(task.runId).data[scopeOf(task.step)];
  const inputs: JsonObject[] = [];
  for (const [key, value] of Object.entries(owner?.inputs ?? {})) {
    inputs.push(keyedFieldOf({ key, value }));
  }
  return inputs;
}

/** O que a etapa deixou: a carga que ela recebeu, pela estrutura, ou os campos do formulário. */
function shownFields(shown: StepLeft): readonly JsonObject[] {
  return capturedFieldsOf(shown) ?? fieldsLeft(shown);
}

/** As etapas do mesmo nível que já deixaram dados, menos a da própria tarefa depois de decidida. */
function stepsOf({ world, task }: TaskInWorld): JsonObject[] {
  const run = world.run(task.runId);
  const document = documentOf({ world, run });
  const steps: JsonObject[] = [];
  for (const [step, left] of Object.entries(run.data)) {
    const isOwn = step === task.step && task.decision !== null;
    if (scopeOf(step) === scopeOf(task.step) && !isOwn) {
      const fields = shownFields({ document, step, left });
      if (fields.length > 0) {
        steps.push({ step, name: stepNameOf({ document, step }), fields });
      }
    }
  }
  return steps;
}

/**
 * Os dados do processo que só o detalhe da tarefa traz; sem dado e sem corte, a chave não vem.
 *
 * NOTE: o `task` guarda os dados do instante em que a tarefa abriu; o falso os lê da execução a cada pedido, o que dá
 * no mesmo enquanto nenhum ramo paralelo anda.
 */
export function taskProcessDataOf({ world, task }: TaskInWorld): JsonObject {
  if (!isBriefed({ world, task })) {
    return {};
  }
  const { omittedFields = 0 } = taskContextOf({ world, taskId: task.taskId });
  const inputs = inputsOf({ world, task });
  const steps = stepsOf({ world, task });
  const isEmpty = inputs.length + steps.length + omittedFields === 0;
  return isEmpty ? {} : { processData: { inputs, steps, omittedFields } };
}
