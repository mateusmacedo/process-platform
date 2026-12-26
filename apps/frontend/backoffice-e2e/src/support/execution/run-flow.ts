import { applyMilestone, closeCardRun } from '../board-service/run-reactions';
import { openActivity } from './activity-opening';
import { adHocOf, isAdHoc } from './ad-hoc-activations';
import { settleParent } from './child-closing';
import { openChild } from './child-opening';
import { openCollection } from './collections';
import { awaitedMessagesOf } from './message-listening';
import type {
  ActivationRecord,
  BoundaryClockRecord,
  ClosingCause,
  OutcomeKind,
  ProgressRecord,
  RunRecord,
  TerminationRecord,
} from './records';
import { openRepetition } from './repetition-opening';
import { type ScriptStop, stepOf } from './run-scripts';
import { listeningOf } from './signal-listening';
import { keepPassedData } from './step-data';
import { stepNameOf } from './step-forms';
import {
  documentOf,
  openTask,
  type RunAt,
  type StepOpening,
} from './task-opening';
import { recordTerminatedScope } from './terminated-scope';
import { openWait } from './wait-opening';

/** O rótulo de cada desfecho, como o `run` o devolve no fim que não declara um. */
const OUTCOME_LABELS: Readonly<Record<OutcomeKind, string>> = {
  completed: 'Concluído',
  rejected: 'Recusado',
  cancelled: 'Cancelado',
  expired: 'Expirado',
  other: 'Outro',
};

interface MilestoneReach extends StepOpening {
  readonly milestone: string;
}

/**
 * O marco: o `run` pede ao `board` levar o card, e o `board` responde na hora, ou, com a coluna cheia e o vínculo que
 * espera a vaga, só quando o card entrar; enquanto isso, a etapa fica em curso, esperando o marco.
 */
function reachMilestone({
  world,
  run,
  scripted,
  milestone,
}: MilestoneReach): ActivationRecord | null {
  const activationId = `activation-${world.nextNumber()}`;
  world.record({
    run,
    type: 'card.milestone-requested.v1',
    body: { activationId, milestone, step: scripted.step },
  });
  const outcome = applyMilestone({
    world: world.board,
    cardId: run.cardId,
    milestone,
  });
  if (outcome === 'waiting') {
    return {
      activationId,
      taskId: null,
      step: scripted.step,
      stepName: stepNameOf({
        document: documentOf({ world, run }),
        step: scripted.step,
      }),
      waiting: 'milestone',
      milestone,
    };
  }
  const moved = outcome === 'moved';
  world.record({
    run,
    type: 'run.milestone-settled.v1',
    body: {
      activationId,
      milestone,
      result: moved ? 'applied' : 'refused',
      reason: moved
        ? null
        : 'O vínculo não leva o card a outra coluna neste marco.',
    },
  });
  return null;
}

/** O andamento dos Laços que as etapas da parada trazem do roteiro, juntos; `undefined` sem nenhum. */
function stopProgress(
  entries: ScriptStop,
): Readonly<Record<string, ProgressRecord>> | undefined {
  let progress: Record<string, ProgressRecord> | undefined;
  for (const entry of entries) {
    const scripted = stepOf(entry);
    if (scripted.loopProgress !== undefined) {
      progress = { ...progress, ...scripted.loopProgress };
    }
  }
  return progress;
}

/** Os relógios das bordas de tempo que as etapas da parada trazem do roteiro. */
function stopClocks(entries: ScriptStop): readonly BoundaryClockRecord[] {
  return entries.flatMap((entry) => stepOf(entry).boundaryClocks ?? []);
}

/**
 * As etapas em curso que a etapa do roteiro abre: a tarefa, os itens do "para cada", as instâncias da etapa que se
 * repete, o marco, a espera sem pessoa, a execução filha ou a atividade do worker.
 */
function openStep(opening: StepOpening): readonly ActivationRecord[] {
  const { world, run, scripted } = opening;
  const { wait } = scripted;
  if (wait?.kind === 'child') {
    return [openChild(opening)];
  }
  if (wait?.kind === 'activity') {
    return [openActivity(opening)];
  }
  if (wait !== undefined) {
    return [openWait({ ...opening, wait })];
  }
  if (scripted.items !== undefined) {
    return openCollection(opening);
  }
  if (scripted.repetition !== undefined) {
    return openRepetition(opening);
  }
  if (scripted.milestone === undefined) {
    return [openTask(opening)];
  }
  const waiting = reachMilestone({
    world,
    run,
    scripted,
    milestone: scripted.milestone,
  });
  return waiting === null ? [] : [waiting];
}

interface OpenedStop extends RunAt {
  readonly activations: readonly ActivationRecord[];
}

/**
 * Os sinais que a parada escuta e as mensagens que ela espera, das etapas do desenho; a que só tem marcos já aplicados
 * não abre etapa nenhuma, e não há desenho a ler.
 */
function stopListening({
  world,
  run,
  activations,
}: OpenedStop): Pick<RunRecord, 'listening' | 'awaitedMessages'> {
  const drawn = activations.filter((activation) => !isAdHoc(activation));
  if (drawn.length === 0) {
    return { listening: [], awaitedMessages: [] };
  }
  const document = documentOf({ world, run });
  return {
    listening: listeningOf({ document, activations: drawn }),
    awaitedMessages: awaitedMessagesOf({ document, activations: drawn }),
  };
}

export interface StopEntry extends RunAt {
  readonly stop: number;
}

function stopsOf({ world, run }: RunAt): readonly ScriptStop[] {
  return world.scriptOf(run.processId).stops;
}

/** O fim do desenho, que espera a última atividade avulsa sair: até lá, a execução segue ativa. */
function finishDrawing({ world, run, stop }: StopEntry): void {
  const { outcome = 'completed', termination } = world.scriptOf(run.processId);
  if (termination === undefined && adHocOf(run).length > 0) {
    world.saveRun({ ...run, stop });
    return;
  }
  closeRun({ world, run, cause: 'completed', outcome, termination });
}

interface EntriesOpening extends RunAt {
  readonly entries: ScriptStop;
}

function openEntries({
  world,
  run,
  entries,
}: EntriesOpening): readonly ActivationRecord[] {
  const activations: ActivationRecord[] = [];
  for (const entry of entries) {
    const scripted = stepOf(entry);
    keepPassedData({ world, run, scripted });
    activations.push(
      ...openStep({ world, run: world.run(run.runId), scripted }),
    );
  }
  return activations;
}

/** Abre as etapas ao lado das que já estão em curso, na mesma parada: o caminho a mais de uma borda que não interrompe. */
export function openBeside({ world, run, entries }: EntriesOpening): void {
  const opened = openEntries({ world, run, entries });
  const current = world.run(run.runId);
  const activations = [...current.activations, ...opened];
  world.saveRun({
    ...current,
    activations,
    ...stopListening({ world, run: current, activations }),
    boundaryClocks: [...(current.boundaryClocks ?? []), ...stopClocks(entries)],
  });
  enterChildren({ world, run: current, activations: opened });
}

/** As execuções filhas das etapas abertas começam só depois de a parada da mãe estar gravada. */
function enterChildren({ world, activations }: OpenedStop): void {
  for (const { childRunId } of activations) {
    if (childRunId !== undefined) {
      enterStop({ world, run: world.run(childRunId), stop: 0 });
    }
  }
}

/** Abre a parada do roteiro: as tarefas e os marcos dela; sem parada, a execução termina pelo fim do desenho. */
export function enterStop({ world, run, stop }: StopEntry): void {
  const stops = stopsOf({ world, run });
  const entries = stops[stop];
  if (entries === undefined) {
    finishDrawing({ world, run, stop });
    return;
  }
  const activations = openEntries({ world, run, entries });
  const current = world.run(run.runId);
  const entered = world.saveRun({
    ...current,
    stop,
    activations: [...adHocOf(current), ...activations],
    ...stopListening({ world, run, activations }),
    boundaryClocks: stopClocks(entries),
    progress: stopProgress(entries),
  });
  enterChildren({ world, run: entered, activations });
  if (activations.length === 0) {
    enterStop({ world, run: entered, stop: stop + 1 });
  }
}

export interface RunClosing extends RunAt {
  readonly cause: ClosingCause;
  readonly outcome?: OutcomeKind;
  readonly reason?: string | null;
  /** O Fim com término que encerrou a execução; sem ele, ela acabou de outro jeito. */
  readonly termination?: TerminationRecord;
}

/** Fecha as tarefas que ainda esperavam a pessoa: a execução acabou, e elas deixam de valer. */
function closeOpenTasks({ world, run }: RunAt): void {
  for (const task of world.tasks) {
    const pending = task.state === 'open' || task.state === 'blocked';
    if (task.runId === run.runId && pending) {
      world.saveTask({ ...task, state: 'closed' });
    }
  }
}

/** O fim da execução (`run.closed.v1`): a execução fecha, as tarefas abertas fecham e o `board` libera o card. */
export function closeRun(closing: RunClosing): void {
  const { world, run, cause, outcome, reason = null, termination } = closing;
  const outcomeRecord =
    outcome === undefined
      ? null
      : { kind: outcome, label: OUTCOME_LABELS[outcome] };
  if (termination !== undefined) {
    recordTerminatedScope({ world, runId: run.runId, end: termination });
  }
  const closed = world.saveRun({
    ...world.run(run.runId),
    lifecycle: 'closed',
    activations: [],
    progress: undefined,
    collections: undefined,
    repetitions: undefined,
    pending: null,
    closing: {
      cause,
      outcome: outcomeRecord,
      reason,
      closedAt: new Date().toISOString(),
      termination,
    },
  });
  closeOpenTasks({ world, run: closed });
  world.closeIncidentsOf(closed.runId);
  world.record({
    run: closed,
    type: 'run.closed.v1',
    body: {
      cardId: closed.cardId,
      boardId: closed.boardId,
      cause,
      outcome: outcomeRecord,
      reason,
      ...(termination === undefined ? {} : { termination: { ...termination } }),
    },
  });
  closeCardRun({
    world: world.board,
    cardId: closed.cardId,
    runId: closed.runId,
  });
  settleParent({ world, child: closed, enterStop });
}
