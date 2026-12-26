import { isSimpleValue } from './collections';
import type { ResultItem, RunRecord, TaskRecord } from './records';
import type { InstanceAnswer, RepetitionRecord } from './repetition-records';
import {
  chosenExitName,
  type DecidedDataParams,
  type DecisionData,
  dataValuesOf,
  fieldDataKeys,
} from './step-data';
import type { RunAt } from './task-opening';

/** A chave com que o motor guarda o nome da saída que cada instância seguiu. */
export const EXIT_KEY = 'saida';

/** A chave com que o motor guarda a observação de cada instância. */
export const NOTE_KEY = 'parecer';

export interface RepetitionSave extends RunAt {
  readonly step: string;
  readonly repetition: RepetitionRecord;
}

/** Grava a repetição em curso na etapa. */
export function saveRepetition({
  world,
  run,
  step,
  repetition,
}: RepetitionSave): RunRecord {
  const current = world.run(run.runId);
  return world.saveRun({
    ...current,
    repetitions: { ...current.repetitions, [step]: repetition },
  });
}

/** O que a instância respondeu; a observação e a saída que não existem faltam. */
function answerOf({ task, asked }: DecisionData): InstanceAnswer {
  const exit = chosenExitName({ task, asked });
  return {
    ...dataValuesOf({ task, values: asked.values }),
    ...(exit === null ? {} : { [EXIT_KEY]: exit }),
    ...(asked.note === null ? {} : { [NOTE_KEY]: asked.note }),
  };
}

/** A resposta da instância, guardada na posição dela até a etapa terminar. */
export function keepInstanceAnswer({
  world,
  run,
  task,
  asked,
}: DecidedDataParams): RunRecord {
  const repetition = run.repetitions?.[task.step];
  if (repetition === undefined || task.repetition === undefined) {
    return run;
  }
  const answers = [...repetition.answers];
  answers[task.repetition.loopCounter - 1] = answerOf({ task, asked });
  return saveRepetition({
    world,
    run,
    step: task.step,
    repetition: { ...repetition, answers },
  });
}

/** As chaves dos dados da etapa: os campos, a saída, só na que escolhe um caminho, e a observação. */
function answerKeysOf(task: TaskRecord): readonly string[] {
  const keys = [...fieldDataKeys(task.fields).values()];
  return task.resolution === 'choose'
    ? [...keys, EXIT_KEY, NOTE_KEY]
    : [...keys, NOTE_KEY];
}

export interface AnswerListsParams {
  /** A tarefa de uma das instâncias, de onde vêm os campos da etapa. */
  readonly task: TaskRecord;
  readonly repetition: RepetitionRecord;
}

/** Os dados que a etapa deixa: por dado, a lista das respostas na ordem das instâncias, vazia na que não respondeu. */
export function answerListsOf({
  task,
  repetition,
}: AnswerListsParams): Record<string, readonly ResultItem[]> {
  const lists: Record<string, readonly ResultItem[]> = {};
  for (const key of answerKeysOf(task)) {
    const list: ResultItem[] = [];
    for (const answer of repetition.answers) {
      const value = answer?.[key];
      list.push(isSimpleValue(value) ? value : null);
    }
    lists[key] = list;
  }
  return lists;
}
