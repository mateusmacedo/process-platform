import type {
  ActivationRecord,
  CollectionRecord,
  DataItem,
  FieldValue,
  FileReferenceRecord,
  JsonObject,
  ProgressRecord,
  ResultItem,
  RunRecord,
  TaskRecord,
} from './records';
import { type ScriptStep, stepOf } from './run-scripts';
import { dataValuesOf, fieldDataKeys, saveStepData } from './step-data';
import { maxConcurrencyOf } from './step-forms';
import {
  documentOf,
  openTask,
  type RunAt,
  type StepOpening,
} from './task-opening';

interface CollectionSave extends RunAt {
  readonly step: string;
  /** Sem ele, a etapa deixa de ter um "para cada" em curso. */
  readonly collection?: CollectionRecord;
}

/** Grava o "para cada" em curso na etapa, ou o tira quando todos os itens terminaram. */
function saveCollection({
  world,
  run,
  step,
  collection,
}: CollectionSave): RunRecord {
  const current = world.run(run.runId);
  const collections: Record<string, CollectionRecord> = {};
  for (const [candidate, kept] of Object.entries(current.collections ?? {})) {
    if (candidate !== step) {
      collections[candidate] = kept;
    }
  }
  if (collection !== undefined) {
    collections[step] = collection;
  }
  return world.saveRun({ ...current, collections });
}

export interface CollectionDrop extends RunAt {
  readonly step: string;
}

/** Tira o "para cada" que uma borda interrompeu, sem gravar resultado: os itens que faltavam não abrem mais. */
export function dropCollection(drop: CollectionDrop): void {
  saveCollection(drop);
}

interface ItemOpening extends RunAt {
  readonly scripted: ScriptStep;
  readonly collection: CollectionRecord;
  readonly index: number;
}

/** A tarefa de um item, com a posição dele na lista e o valor. */
function openItem({
  world,
  run,
  scripted,
  collection,
  index,
}: ItemOpening): ActivationRecord {
  const value = collection.items[index];
  if (value === undefined) {
    throw new Error(
      `O "para cada" de ${scripted.step} não tem o item ${index}.`,
    );
  }
  return openTask({
    world,
    run: world.run(run.runId),
    scripted,
    item: { index, value },
  });
}

/**
 * O "para cada" que a etapa do roteiro abre: a lista que o roteiro diz que o interpretador leu, o teto do bloco no
 * desenho e os primeiros itens até ele, cada um com a tarefa própria. A lista vazia sai direto, sem itens (ADR 0041).
 */
export function openCollection(opening: StepOpening): ActivationRecord[] {
  const { world, run, scripted } = opening;
  const items = scripted.items ?? [];
  if (items.length === 0) {
    return [];
  }
  const maxConcurrency = maxConcurrencyOf({
    document: documentOf({ world, run }),
    step: scripted.step,
  });
  const opened = Math.min(maxConcurrency, items.length);
  const results = Array.from(items, () => null);
  const collection: CollectionRecord = {
    items,
    maxConcurrency,
    next: opened,
    done: 0,
    results,
  };
  saveCollection({ world, run, step: scripted.step, collection });
  const activations: ActivationRecord[] = [];
  for (let index = 0; index < opened; index += 1) {
    activations.push(openItem({ world, run, scripted, collection, index }));
  }
  return activations;
}

export interface ItemResult extends RunAt {
  readonly task: TaskRecord;
  readonly values: JsonObject;
}

/** Os valores que a decisão do item deixou, pela chave do campo, guardados na posição do item. */
export function keepItemResult({
  world,
  run,
  task,
  values,
}: ItemResult): RunRecord {
  const collection = run.collections?.[task.step];
  if (collection === undefined || task.item === undefined) {
    return run;
  }
  const results = [...collection.results];
  results[task.item.index] = dataValuesOf({ task, values });
  return saveCollection({
    world,
    run,
    step: task.step,
    collection: { ...collection, results, done: collection.done + 1 },
  });
}

/** O valor de um campo que não é lista: o resultado de cada item não tem lista (ADR 0041). */
export function isSimpleValue(
  value: FieldValue | undefined,
): value is DataItem | FileReferenceRecord | boolean {
  return value !== undefined && !Array.isArray(value);
}

interface ResultParams {
  readonly task: TaskRecord;
  readonly collection: CollectionRecord;
}

/**
 * O resultado do "para cada": por campo, a lista dos valores dele em cada item, na ordem da fonte, com `null` no item
 * sem valor; o campo que nenhum item preencheu fica de fora (ADR 0041).
 */
function resultLists({
  task,
  collection,
}: ResultParams): Record<string, readonly ResultItem[]> {
  const keys = fieldDataKeys(task.fields);
  const lists: Record<string, readonly ResultItem[]> = {};
  for (const field of task.fields) {
    const key = keys.get(field.id) ?? field.id;
    const list: ResultItem[] = [];
    let filled = false;
    for (const result of collection.results) {
      const value = result?.[key];
      if (isSimpleValue(value)) {
        list.push(value);
        filled = true;
      } else {
        list.push(null);
      }
    }
    if (filled) {
      lists[key] = list;
    }
  }
  return lists;
}

export interface StepLookup extends RunAt {
  readonly step: string;
}

/** A etapa da parada em curso no roteiro, de onde vêm o responsável, o prazo e os valores iniciais do item seguinte. */
export function scriptedStep({ world, run, step }: StepLookup): ScriptStep {
  const entries = world.scriptOf(run.processId).stops[run.stop] ?? [];
  for (const entry of entries) {
    const scripted = stepOf(entry);
    if (scripted.step === step) {
      return scripted;
    }
  }
  return { step };
}

export interface ItemSettling extends RunAt {
  readonly task: TaskRecord;
  /** As outras etapas em curso, sem a do item que terminou. */
  readonly others: readonly ActivationRecord[];
}

/**
 * Um item terminou: o seguinte da lista abre no lugar dele; sem seguinte, e com o último item concluído, o "para cada"
 * grava o resultado e sai. Devolve as etapas em curso depois disso.
 */
export function settleItem({
  world,
  run,
  task,
  others,
}: ItemSettling): readonly ActivationRecord[] {
  const current = world.run(run.runId);
  const collection = current.collections?.[task.step];
  if (collection === undefined) {
    return others;
  }
  if (collection.next < collection.items.length) {
    const advanced = { ...collection, next: collection.next + 1 };
    saveCollection({ world, run, step: task.step, collection: advanced });
    const opened = openItem({
      world,
      run,
      scripted: scriptedStep({ world, run: current, step: task.step }),
      collection,
      index: collection.next,
    });
    return [...others, opened];
  }
  if (collection.done < collection.items.length) {
    return others;
  }
  saveStepData({
    world,
    run,
    step: task.step,
    stepData: {
      values: resultLists({ task, collection }),
      exit: null,
      note: null,
      inputs: {},
    },
  });
  saveCollection({ world, run, step: task.step });
  return others;
}

/** O andamento de cada "para cada" em curso, pelo endereço da etapa: os itens concluídos e o total. */
export function collectionProgress(
  run: RunRecord,
): Readonly<Record<string, ProgressRecord>> {
  const progress: Record<string, ProgressRecord> = {};
  for (const [step, collection] of Object.entries(run.collections ?? {})) {
    progress[step] = { done: collection.done, total: collection.items.length };
  }
  return progress;
}
