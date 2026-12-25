import { applyMilestone, closeCardRun } from '../board-service/run-reactions';
import { openActivity } from './activity-opening';
import { settleParent } from './child-closing';
import { openChild } from './child-opening';
import { openCollection } from './collections';
import { awaitedMessagesOf } from './message-listening';
import type {
  ActivationRecord,
  ClosingCause,
  OutcomeKind,
  ProgressRecord,
  RunRecord,
} from './records';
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

/**
 * As etapas em curso que a etapa do roteiro abre: a tarefa, os itens do "para cada", o marco, a espera sem pessoa, a
 * execução filha ou a atividade do worker.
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
 * Os sinais que a parada escuta e as mensagens que ela espera; a que só tem marcos já aplicados não abre etapa nenhuma,
 * e não há desenho a ler.
 */
function stopListening({
  world,
  run,
  activations,
}: OpenedStop): Pick<RunRecord, 'listening' | 'awaitedMessages'> {
  if (activations.length === 0) {
    return { listening: [], awaitedMessages: [] };
  }
  const document = documentOf({ world, run });
  return {
    listening: listeningOf({ document, activations }),
    awaitedMessages: awaitedMessagesOf({ document, activations }),
  };
}

export interface StopEntry extends RunAt {
  readonly stop: number;
}

function stopsOf({ world, run }: RunAt): readonly ScriptStop[] {
  return world.scriptOf(run.processId).stops;
}

/** Abre a parada do roteiro: as tarefas e os marcos dela; sem parada, a execução termina pelo fim do desenho. */
export function enterStop({ world, run, stop }: StopEntry): void {
  const stops = stopsOf({ world, run });
  const entries = stops[stop];
  if (entries === undefined) {
    const outcome = world.scriptOf(run.processId).outcome ?? 'completed';
    closeRun({ world, run, cause: 'completed', outcome });
    return;
  }
  const activations: ActivationRecord[] = [];
  for (const entry of entries) {
    const scripted = stepOf(entry);
    keepPassedData({ world, run, scripted });
    activations.push(
      ...openStep({ world, run: world.run(run.runId), scripted }),
    );
  }
  const entered = world.saveRun({
    ...world.run(run.runId),
    stop,
    activations,
    ...stopListening({ world, run, activations }),
    progress: stopProgress(entries),
  });
  for (const activation of activations) {
    if (activation.childRunId !== undefined) {
      enterStop({ world, run: world.run(activation.childRunId), stop: 0 });
    }
  }
  if (activations.length === 0) {
    enterStop({ world, run: entered, stop: stop + 1 });
  }
}

export interface RunClosing extends RunAt {
  readonly cause: ClosingCause;
  readonly outcome?: OutcomeKind;
  readonly reason?: string | null;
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
  const { world, run, cause, outcome, reason = null } = closing;
  const outcomeRecord =
    outcome === undefined
      ? null
      : { kind: outcome, label: OUTCOME_LABELS[outcome] };
  const closed = world.saveRun({
    ...world.run(run.runId),
    lifecycle: 'closed',
    activations: [],
    progress: undefined,
    collections: undefined,
    pending: null,
    closing: {
      cause,
      outcome: outcomeRecord,
      reason,
      closedAt: new Date().toISOString(),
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
    },
  });
  closeCardRun({
    world: world.board,
    cardId: closed.cardId,
    runId: closed.runId,
  });
  settleParent({ world, child: closed, enterStop });
}
