import type { RunBoundary } from '@/shared/api/run-boundaries-contract';
import type { RunActivation, RunData } from '@/shared/api/run-contract';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import type { RunSignalSubscription } from '@/shared/api/run-signals-contract';
import {
  type ActivityWait,
  activityWaitOf,
} from '@/shared/process/activity-text';
import { compensationName } from '@/shared/process/compensation';
import {
  type IncidentWait,
  incidentWaitOf,
} from '@/shared/process/incident-wait';
import { type SignalWait, signalWaitOf } from '@/shared/process/signal-wait';

import type {
  StepChild,
  StepCompensation,
  StepMessageWait,
} from '../viewer/step-details';
import { runStatusText } from './run-texts';

/** O que cada etapa em curso espera, pelo endereço da etapa, como o painel do bloco no diagrama o mostra. */
export interface WaitMarks {
  /** As etapas em curso que uma pessoa resolve. */
  readonly personWaits: Set<string>;
  /** Os vencimentos dos temporizadores em curso. */
  readonly timerDueAts: Map<string, string[]>;
  /** Os eventos de borda que ainda podem disparar. */
  readonly boundaries: Map<string, RunBoundary[]>;
  /** As esperas por sinal em curso. */
  readonly signalWaits: Map<string, SignalWait[]>;
  /** Os sinais que cada etapa escuta, pela espera dela ou por uma borda. */
  readonly signalSubscriptions: Map<string, RunSignalSubscription[]>;
  /** As mensagens que cada etapa espera, por ela mesma ou por uma borda. */
  readonly messageWaits: Map<string, StepMessageWait[]>;
  /** As esperas por intervenção em curso. */
  readonly incidentWaits: Map<string, IncidentWait[]>;
  /** As filhas esperadas. */
  readonly childWaits: Map<string, StepChild[]>;
  /** As atividades automáticas em execução. */
  readonly activityWaits: Map<string, ActivityWait[]>;
  /** As compensações em curso, pelo endereço da etapa concluída que elas desfazem. */
  readonly compensations: Map<string, StepCompensation[]>;
}

/** As marcas de espera de uma execução que ainda não leu nenhuma etapa. */
export function emptyWaitMarks(): WaitMarks {
  return {
    personWaits: new Set(),
    timerDueAts: new Map(),
    boundaries: new Map(),
    signalWaits: new Map(),
    signalSubscriptions: new Map(),
    messageWaits: new Map(),
    incidentWaits: new Map(),
    childWaits: new Map(),
    activityWaits: new Map(),
    compensations: new Map(),
  };
}

function addTimerDueAt(marks: WaitMarks, activation: RunActivation) {
  if (activation.waiting !== 'time' || activation.dueAt === undefined) {
    return;
  }
  const dueAts = marks.timerDueAts.get(activation.step) ?? [];
  if (!dueAts.includes(activation.dueAt)) {
    dueAts.push(activation.dueAt);
  }
  marks.timerDueAts.set(activation.step, dueAts);
}

function addSignalWait(marks: WaitMarks, activation: RunActivation) {
  const wait = signalWaitOf(activation);
  if (wait === null) {
    return;
  }
  const waits = marks.signalWaits.get(activation.step) ?? [];
  waits.push(wait);
  marks.signalWaits.set(activation.step, waits);
}

interface AddIncidentWaitParams {
  readonly marks: WaitMarks;
  readonly activation: RunActivation;
  readonly incidents: readonly IncidentData[];
}

function addIncidentWait({
  marks,
  activation,
  incidents,
}: AddIncidentWaitParams) {
  if (activation.waiting !== 'incident') {
    return;
  }
  const waits = marks.incidentWaits.get(activation.step) ?? [];
  waits.push(incidentWaitOf(activation, incidents));
  marks.incidentWaits.set(activation.step, waits);
}

interface AddChildWaitParams {
  readonly marks: WaitMarks;
  readonly activation: RunActivation;
  readonly children: readonly RunData[];
}

function addChildWait({ marks, activation, children }: AddChildWaitParams) {
  if (activation.waiting !== 'child') {
    return;
  }
  const child = children.find(
    (item) =>
      item.runId === activation.childRunId ||
      (activation.activationId !== '' &&
        item.parentActivationId === activation.activationId),
  );
  const waits = marks.childWaits.get(activation.step) ?? [];
  waits.push({
    childRunId: activation.childRunId ?? child?.runId,
    stateText: child === undefined ? undefined : runStatusText(child),
  });
  marks.childWaits.set(activation.step, waits);
}

function addActivityWait(marks: WaitMarks, activation: RunActivation) {
  if (activation.waiting !== 'activity') {
    return;
  }
  const waits = marks.activityWaits.get(activation.step) ?? [];
  waits.push(activityWaitOf(activation));
  marks.activityWaits.set(activation.step, waits);
}

export interface AddWaitMarksParams {
  readonly marks: WaitMarks;
  readonly activation: RunActivation;
  /** Os incidentes abertos da execução da ativação, que dão a causa das etapas paradas. */
  readonly incidents: readonly IncidentData[];
  /** As execuções filhas da execução, que dão o estado de cada filha esperada. */
  readonly children: readonly RunData[];
}

/** Leva a espera da etapa em curso (pessoa, temporizador, sinal, intervenção, filha ou atividade) para as marcas dela. */
export function addWaitMarks({
  marks,
  activation,
  incidents,
  children,
}: AddWaitMarksParams) {
  if (activation.waiting === 'person') {
    marks.personWaits.add(activation.step);
  }
  addTimerDueAt(marks, activation);
  addSignalWait(marks, activation);
  addIncidentWait({ marks, activation, incidents });
  addChildWait({ marks, activation, children });
  addActivityWait(marks, activation);
}

/**
 * Leva os eventos de borda armados para a etapa a que estão presos: os da etapa em curso, que vêm na ativação, e os do
 * subprocesso desenhado por dentro, que não tem ativação.
 */
export function addBoundaries(marks: WaitMarks, run: RunData) {
  const armed = [
    ...run.activations.flatMap((activation) => activation.boundaries ?? []),
    ...(run.blockBoundaries ?? []),
  ];
  for (const boundary of armed) {
    const boundaries = marks.boundaries.get(boundary.step) ?? [];
    boundaries.push(boundary);
    marks.boundaries.set(boundary.step, boundaries);
  }
}

/** Leva o sinal escutado para a etapa que o escuta. */
export function addSignalSubscription(
  marks: WaitMarks,
  subscription: RunSignalSubscription,
) {
  const subscriptions = marks.signalSubscriptions.get(subscription.step) ?? [];
  subscriptions.push(subscription);
  marks.signalSubscriptions.set(subscription.step, subscriptions);
}

/** Leva a mensagem esperada para a etapa que a espera. */
export function addMessageWait(marks: WaitMarks, wait: StepMessageWait) {
  const waits = marks.messageWaits.get(wait.step) ?? [];
  waits.push(wait);
  marks.messageWaits.set(wait.step, waits);
}

/** Leva a compensação em curso para a etapa concluída que ela desfaz. */
export function addCompensation(marks: WaitMarks, activation: RunActivation) {
  const original = activation.compensationOf;
  if (original === undefined) {
    return;
  }
  const compensations = marks.compensations.get(original) ?? [];
  compensations.push({
    activationId: activation.activationId,
    name: compensationName(activation),
  });
  marks.compensations.set(original, compensations);
}
