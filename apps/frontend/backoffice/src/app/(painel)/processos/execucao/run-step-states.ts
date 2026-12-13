import type {
  RunActivation,
  RunData,
  TimelineEntry,
} from '@/shared/api/run-contract';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import type { CollectionItem } from '@/shared/process/collection-item';
import { compensationName } from '@/shared/process/compensation';
import {
  type IncidentWait,
  incidentWaitOf,
} from '@/shared/process/incident-wait';
import { type SignalWait, signalWaitOf } from '@/shared/process/signal-wait';
import {
  exitKey,
  type RunEvent,
  type StepState,
  type StepStates,
} from '@/shared/process/step-marks';
import { isFilledText } from '@/shared/process/stored-values';

import type { DocumentStep } from '../viewer/document-steps';
import {
  type StepChild,
  type StepCompensation,
  type StepDetails,
  UNNAMED_STEP,
} from '../viewer/step-details';
import { runStatusText } from './run-texts';

const DECIDED = 'run.step-decided.v1';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
}

function exitsOf(entry: TimelineEntry): readonly string[] {
  const exits = entry.body.exits;
  return Array.isArray(exits) ? exits.filter(isFilledText) : [];
}

/** O fato de etapa resolvida dito como registro do painel do diagrama. */
function decidedEvent(entry: TimelineEntry): RunEvent {
  const exits = exitsOf(entry);
  return {
    at: entry.occurredAt,
    kind: exits.length > 1 ? 'choice' : 'step',
    stepRef: textOf(entry.body.step),
    label: textOf(entry.body.stepName),
  };
}

/** As marcas e os detalhes do diagrama de uma execução, lidos do `run`. */
export interface RunMarks extends StepStates {
  readonly details: ReadonlyMap<string, StepDetails>;
}

export interface RunMarksParams {
  readonly run: RunData;
  /** A linha do tempo inteira que a tela leu, do fato mais recente ao mais antigo. */
  readonly timeline: readonly TimelineEntry[];
  /** As etapas do desenho da versão, de onde vêm os nomes das etapas que o `run` marca sem fato na linha do tempo. */
  readonly steps: readonly DocumentStep[];
  /** Os incidentes abertos da execução, que dão a causa das etapas paradas; sem eles, as etapas ficam com o texto geral. */
  readonly incidents?: readonly IncidentData[];
  /** As execuções filhas da execução, que dão o estado de cada filha esperada; sem elas, o painel mostra só o link. */
  readonly children?: readonly RunData[];
}

interface MarksDraft {
  readonly states: Map<string, StepState>;
  readonly takenExits: Set<string>;
  readonly names: Map<string, string>;
  readonly events: Map<string, RunEvent[]>;
  /** Os itens do "para cada" em curso, pelo endereço da etapa, um por ativação. */
  readonly items: Map<string, CollectionItem[]>;
  /** Os vencimentos dos temporizadores em curso, pelo endereço da etapa. */
  readonly timerDueAts: Map<string, string[]>;
  /** As esperas por sinal em curso, pelo endereço da etapa. */
  readonly signalWaits: Map<string, SignalWait[]>;
  /** As esperas por intervenção em curso, pelo endereço da etapa. */
  readonly incidentWaits: Map<string, IncidentWait[]>;
  /** As filhas esperadas, pelo endereço da etapa. */
  readonly childWaits: Map<string, StepChild[]>;
  /** As compensações em curso, pelo endereço da etapa concluída que elas desfazem. */
  readonly compensations: Map<string, StepCompensation[]>;
}

function addDecided(draft: MarksDraft, entry: TimelineEntry) {
  const stepRef = textOf(entry.body.step);
  if (stepRef === '') {
    return;
  }
  draft.states.set(stepRef, 'done');
  draft.names.set(stepRef, textOf(entry.body.stepName) || stepRef);
  for (const exitId of exitsOf(entry)) {
    draft.takenExits.add(exitKey({ stepRef, exitId }));
  }
  const events = draft.events.get(stepRef) ?? [];
  events.push(decidedEvent(entry));
  draft.events.set(stepRef, events);
}

/** O estado que o `run` guardou depois do último passo vale no lugar do que a linha do tempo deixa ver. */
function applyStepStates(draft: MarksDraft, stepStates: StepStates) {
  draft.states.clear();
  for (const [stepRef, state] of stepStates.states) {
    draft.states.set(stepRef, state);
  }
  draft.takenExits.clear();
  for (const key of stepStates.takenExits) {
    draft.takenExits.add(key);
  }
}

interface NameStepsParams {
  readonly draft: MarksDraft;
  readonly steps: readonly DocumentStep[];
}

/** A etapa marcada sem nome do `run` (o início, uma junção, uma decisão automática) leva o nome do desenho. */
function nameMarkedSteps({ draft, steps }: NameStepsParams) {
  const labels = new Map<string, string>();
  for (const step of steps) {
    labels.set(step.stepRef, step.label.trim() || UNNAMED_STEP);
  }
  for (const stepRef of draft.states.keys()) {
    if (!draft.names.has(stepRef)) {
      draft.names.set(stepRef, labels.get(stepRef) ?? stepRef);
    }
  }
}

function addTimerDueAt(draft: MarksDraft, activation: RunActivation) {
  if (activation.waiting !== 'time' || activation.dueAt === undefined) {
    return;
  }
  const dueAts = draft.timerDueAts.get(activation.step) ?? [];
  if (!dueAts.includes(activation.dueAt)) {
    dueAts.push(activation.dueAt);
  }
  draft.timerDueAts.set(activation.step, dueAts);
}

function addSignalWait(draft: MarksDraft, activation: RunActivation) {
  const wait = signalWaitOf(activation);
  if (wait === null) {
    return;
  }
  const waits = draft.signalWaits.get(activation.step) ?? [];
  waits.push(wait);
  draft.signalWaits.set(activation.step, waits);
}

interface AddIncidentWaitParams {
  readonly draft: MarksDraft;
  readonly activation: RunActivation;
  readonly incidents: readonly IncidentData[];
}

function addIncidentWait({
  draft,
  activation,
  incidents,
}: AddIncidentWaitParams) {
  if (activation.waiting !== 'incident') {
    return;
  }
  const waits = draft.incidentWaits.get(activation.step) ?? [];
  waits.push(incidentWaitOf(activation, incidents));
  draft.incidentWaits.set(activation.step, waits);
}

interface AddChildWaitParams {
  readonly draft: MarksDraft;
  readonly activation: RunActivation;
  readonly children: readonly RunData[];
}

function addChildWait({ draft, activation, children }: AddChildWaitParams) {
  if (activation.waiting !== 'child') {
    return;
  }
  const child = children.find(
    (item) =>
      item.runId === activation.childRunId ||
      (activation.activationId !== '' &&
        item.parentActivationId === activation.activationId),
  );
  const waits = draft.childWaits.get(activation.step) ?? [];
  waits.push({
    childRunId: activation.childRunId ?? child?.runId,
    stateText: child === undefined ? undefined : runStatusText(child),
  });
  draft.childWaits.set(activation.step, waits);
}

function addCompensation(draft: MarksDraft, activation: RunActivation) {
  const original = activation.compensationOf;
  if (original === undefined) {
    return;
  }
  const compensations = draft.compensations.get(original) ?? [];
  compensations.push({
    activationId: activation.activationId,
    name: compensationName(activation),
  });
  draft.compensations.set(original, compensations);
}

function nearestFirst(dueAts: readonly string[] | undefined) {
  return dueAts?.toSorted(
    (left, right) => Date.parse(left) - Date.parse(right),
  );
}

function detailsOf(draft: MarksDraft): ReadonlyMap<string, StepDetails> {
  const details = new Map<string, StepDetails>();
  for (const [stepRef, name] of draft.names) {
    details.set(stepRef, {
      stepRef,
      name,
      state: draft.states.get(stepRef),
      entries: [],
      events: draft.events.get(stepRef) ?? [],
      openItems: draft.items.get(stepRef),
      timerDueAts: nearestFirst(draft.timerDueAts.get(stepRef)),
      signalWaits: draft.signalWaits.get(stepRef),
      incidentWaits: draft.incidentWaits.get(stepRef),
      childWaits: draft.childWaits.get(stepRef),
      compensations: draft.compensations.get(stepRef),
    });
  }
  return details;
}

/**
 * O que o diagrama marca, lido do `run`: com `stepStates`, como a simulação (etapas atravessadas sozinhas, espera
 * numa junção, em curso, resolvidas, saídas percorridas e o andamento dos Laços e dos "para cada"); sem ele (execução
 * antiga), a etapa do fato `run.step-decided.v1` fica concluída, com as saídas dela. A etapa em curso (`activations`)
 * fica ativa, com os itens do "para cada" em curso, e o painel do bloco mostra os registros de resolução de cada etapa
 * tocada.
 */
export function runMarks({
  run,
  timeline,
  steps,
  incidents = [],
  children = [],
}: RunMarksParams): RunMarks {
  const draft: MarksDraft = {
    states: new Map(),
    takenExits: new Set(),
    names: new Map(),
    events: new Map(),
    items: new Map(),
    timerDueAts: new Map(),
    signalWaits: new Map(),
    incidentWaits: new Map(),
    childWaits: new Map(),
    compensations: new Map(),
  };
  const incidentsOfRun = incidents.filter((item) => item.runId === run.runId);
  const oldestFirst = [...timeline].reverse();
  for (const entry of oldestFirst) {
    if (entry.type === DECIDED) {
      addDecided(draft, entry);
    }
  }
  if (run.stepStates !== null) {
    applyStepStates(draft, run.stepStates);
  }
  for (const activation of run.activations) {
    if (activation.compensationOf !== undefined) {
      addCompensation(draft, activation);
      continue;
    }
    draft.states.set(activation.step, 'active');
    draft.names.set(activation.step, activation.stepName);
    if (activation.item !== undefined) {
      const items = draft.items.get(activation.step) ?? [];
      items.push(activation.item);
      draft.items.set(activation.step, items);
    }
    addTimerDueAt(draft, activation);
    addSignalWait(draft, activation);
    addIncidentWait({ draft, activation, incidents: incidentsOfRun });
    addChildWait({ draft, activation, children });
  }
  nameMarkedSteps({ draft, steps });
  return {
    states: draft.states,
    takenExits: draft.takenExits,
    progress: run.stepStates?.progress,
    details: detailsOf(draft),
  };
}
