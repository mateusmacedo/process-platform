import { type ItemSettling, scriptedStep } from './collections';
import type { ActivationRecord, TaskRecord } from './records';
import { answerListsOf, EXIT_KEY, saveRepetition } from './repetition-answers';
import { openInstance, scriptedRepetitionOf } from './repetition-opening';
import type {
  RepetitionRecord,
  ScriptedRepetition,
} from './repetition-records';
import { saveStepData } from './step-data';
import type { RunAt } from './task-opening';

const SYSTEM_ACTOR = 'system';
const COMPLETION_CONDITION = 'completion_condition';
const ALL_INSTANCES = 'all_instances';

interface EndedInstance {
  readonly task: TaskRecord;
  readonly state: RepetitionRecord;
}

/** A conta com a instância que acabou de terminar: respondida ou, vencida, sem resposta. */
function countedState({ task, state }: EndedInstance): RepetitionRecord {
  return task.state === 'decided'
    ? { ...state, completed: state.completed + 1 }
    : { ...state, terminated: state.terminated + 1 };
}

interface ConditionCheck extends EndedInstance {
  readonly scripted: ScriptedRepetition;
}

/** A condição de conclusão, conferida só depois de uma resposta, como no motor. */
function endsEarly({ task, state, scripted }: ConditionCheck): boolean {
  const { endsWith } = scripted;
  if (endsWith === undefined || task.state !== 'decided') {
    return false;
  }
  const matching = state.answers.filter(
    (answer) => answer?.[EXIT_KEY] === endsWith.exit,
  );
  return matching.length >= endsWith.answers;
}

interface RepetitionEnding extends RunAt, EndedInstance {
  readonly ending: string;
}

/** O fim da etapa: a linha do tempo diz por que terminou e quantas instâncias, e as respostas viram os dados dela. */
function endRepetition({
  world,
  run,
  task,
  state,
  ending,
}: RepetitionEnding): void {
  const { step, stepName } = task;
  const { mode, opened, completed, terminated } = state;
  world.record({
    run,
    type: 'run.repetition-ended.v1',
    body: {
      step,
      stepName,
      mode,
      created: opened,
      completed,
      terminated,
      ending,
    },
    actor: SYSTEM_ACTOR,
  });
  const values = answerListsOf({ task, repetition: state });
  const stepData = { values, exit: null, note: null, inputs: {} };
  const saved = saveStepData({ world, run, step, stepData });
  const running = Object.entries(saved.repetitions ?? {}).filter(
    ([candidate]) => candidate !== step,
  );
  world.saveRun({ ...saved, repetitions: Object.fromEntries(running) });
}

interface InstanceDismissal extends RunAt {
  readonly activation: ActivationRecord;
}

/** A instância que a condição dispensou: a tarefa dela sai da caixa das pessoas e não aceita mais decisão. */
function dismissInstance({ world, run, activation }: InstanceDismissal): void {
  const { activationId, taskId } = activation;
  if (taskId === null) {
    return;
  }
  world.saveTask({
    ...world.task(taskId),
    state: 'superseded',
    withdrawal: {
      reason: COMPLETION_CONDITION,
      withdrawnAt: new Date().toISOString(),
    },
  });
  world.record({
    run,
    type: 'task.withdrawn.v1',
    body: { taskId, activationId, reason: COMPLETION_CONDITION },
    actor: SYSTEM_ACTOR,
  });
}

interface EarlyEnding extends RunAt, EndedInstance {
  readonly others: readonly ActivationRecord[];
}

/** A condição encerrou a etapa: as instâncias abertas são dispensadas. Devolve as etapas em curso depois disso. */
function endEarly({
  world,
  run,
  task,
  state,
  others,
}: EarlyEnding): readonly ActivationRecord[] {
  const open = others.filter(({ step }) => step === task.step);
  const terminated = state.terminated + open.length;
  endRepetition({
    world,
    run,
    task,
    state: { ...state, terminated },
    ending: COMPLETION_CONDITION,
  });
  for (const activation of open) {
    dismissInstance({ world, run, activation });
  }
  return others.filter(({ step }) => step !== task.step);
}

/**
 * Uma instância terminou: com a condição verdadeira, a etapa acaba; sem ela, abre a seguinte, e a última grava as
 * respostas e sai. Devolve as etapas em curso depois disso.
 */
export function settleRepetition({
  world,
  run,
  task,
  others,
}: ItemSettling): readonly ActivationRecord[] {
  const { step } = task;
  const current = world.run(run.runId);
  const before = current.repetitions?.[step];
  if (before === undefined) {
    return others;
  }
  const opening = {
    world,
    run,
    scripted: scriptedStep({ world, run: current, step }),
  };
  const state = countedState({ task, state: before });
  if (endsEarly({ task, state, scripted: scriptedRepetitionOf(opening) })) {
    return endEarly({ world, run, task, state, others });
  }
  if (state.opened < state.total) {
    const next = { ...state, opened: state.opened + 1 };
    saveRepetition({ world, run, step, repetition: next });
    const opened = openInstance({ ...opening, state, index: state.opened });
    return [...others, opened];
  }
  if (state.completed + state.terminated < state.total) {
    saveRepetition({ world, run, step, repetition: state });
    return others;
  }
  endRepetition({ world, run, task, state, ending: ALL_INSTANCES });
  return others;
}
