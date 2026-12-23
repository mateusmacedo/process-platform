import type {
  DataItem,
  DataValue,
  DecisionAction,
  JsonObject,
  RunRecord,
  StepDataRecord,
  TaskRecord,
} from './records';
import type { ScriptStep, ScriptStepData } from './run-scripts';
import type { ExecutionWorld } from './world';

function isDataItem(value: unknown): value is DataItem {
  return typeof value === 'string' || typeof value === 'number';
}

export function isDataValue(value: unknown): value is DataValue {
  if (Array.isArray(value)) {
    return value.every(isDataItem);
  }
  return isDataItem(value) || typeof value === 'boolean';
}

/** As chaves que o motor preenche em toda etapa; um campo não as usa. */
const STEP_DATA_KEYS: readonly string[] = ['saida', 'parecer'];

/** A chave sugerida pelo nome: sem acento, em minúsculas e com `_` no lugar do que não é letra nem dígito. */
function suggestedKey(name: string): string {
  const plain = name
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .toLowerCase();
  const words = plain.split(/[^a-z0-9]+/).filter((word) => word !== '');
  const joined = words.join('_');
  return /^[a-z]/.test(joined) ? joined : `dado_${joined}`;
}

/**
 * A chave de cada campo, pelo id, como o `run` guarda os dados: a escrita, que só vem no formulário com regra de
 * exibição, ou a sugerida pelo nome do campo ("Campo N" sem nome), única no bloco e sem as chaves do motor.
 */
export function fieldDataKeys(
  fields: TaskRecord['fields'],
): Map<string, string> {
  const keys = new Map<string, string>();
  const taken = new Set(STEP_DATA_KEYS);
  let position = 0;
  for (const field of fields) {
    position += 1;
    const base =
      field.key ?? suggestedKey(field.label.trim() || `Campo ${position}`);
    let key = base;
    let count = 2;
    while (taken.has(key)) {
      key = `${base}_${count}`;
      count += 1;
    }
    taken.add(key);
    keys.set(field.id, key);
  }
  return keys;
}

export interface DecidedValues {
  readonly task: TaskRecord;
  readonly values: JsonObject;
}

/** Os valores da decisão pela chave do campo; o que não é texto, número, marca nem lista deles fica de fora. */
export function dataValuesOf({
  task,
  values,
}: DecidedValues): Record<string, DataValue> {
  const keys = fieldDataKeys(task.fields);
  const kept: Record<string, DataValue> = {};
  for (const [fieldId, value] of Object.entries(values)) {
    if (isDataValue(value)) {
      kept[keys.get(fieldId) ?? fieldId] = value;
    }
  }
  return kept;
}

/** O que a pessoa pediu na decisão, do que fica nos dados da etapa. */
interface AskedDecision {
  readonly action: DecisionAction;
  readonly exits: readonly string[];
  readonly values: JsonObject;
  readonly note: string | null;
}

interface DecisionData {
  readonly task: TaskRecord;
  readonly asked: AskedDecision;
}

/** O nome da saída escolhida; concluir e acionar uma exceção não seguem uma saída com nome. */
function chosenExitName({ task, asked }: DecisionData): string | null {
  if (asked.action !== 'choose') {
    return null;
  }
  const chosen = task.choices.find((choice) => choice.id === asked.exits[0]);
  return chosen?.name ?? null;
}

export interface StepDataSave {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
  readonly step: string;
  readonly stepData: StepDataRecord;
}

/** Grava o que a etapa deixou; a etapa que roda de novo substitui o que tinha deixado (ADR 0019). */
export function saveStepData({
  world,
  run,
  step,
  stepData,
}: StepDataSave): RunRecord {
  const current = world.run(run.runId);
  return world.saveRun({
    ...current,
    data: { ...current.data, [step]: stepData },
  });
}

export interface DecidedDataParams extends DecisionData {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
}

/** Os dados da etapa decidida, como o interpretador os guarda: os valores, a saída escolhida e a observação. */
export function keepDecidedData(params: DecidedDataParams): RunRecord {
  const { world, run, task, asked } = params;
  return saveStepData({
    world,
    run,
    step: task.step,
    stepData: {
      values: dataValuesOf({ task, values: asked.values }),
      exit: chosenExitName({ task, asked }),
      note: asked.note,
      inputs: {},
    },
  });
}

function scriptedData(scripted: ScriptStepData): StepDataRecord {
  return {
    values: { ...scripted.values },
    exit: scripted.exit ?? null,
    note: null,
    inputs: { ...scripted.inputs },
  };
}

export interface PassedDataParams {
  readonly world: ExecutionWorld;
  readonly run: RunRecord;
  readonly scripted: ScriptStep;
}

/** Grava o que as etapas resolvidas sem pessoa no caminho até a etapa do roteiro deixaram. */
export function keepPassedData({
  world,
  run,
  scripted,
}: PassedDataParams): void {
  for (const [step, passed] of Object.entries(scripted.passedThrough ?? {})) {
    saveStepData({ world, run, step, stepData: scriptedData(passed) });
  }
}
