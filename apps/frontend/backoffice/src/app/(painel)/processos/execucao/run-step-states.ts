import type { RunData, TimelineEntry } from '@/shared/api/run-contract';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import type { CollectionItem } from '@/shared/process/collection-item';
import {
  exitKey,
  type RunEvent,
  type StepProgress,
  type StepState,
  type StepStates,
} from '@/shared/process/step-marks';
import { isFilledText } from '@/shared/process/stored-values';

import { type Declarations, EMPTY_DECLARATIONS } from '../model/declarations';
import { withInstances } from '../step-instances';
import {
  type BoundaryNames,
  NO_BOUNDARIES,
} from '../viewer/document-boundaries';
import type { DocumentStep } from '../viewer/document-steps';
import { type StepDetails, UNNAMED_STEP } from '../viewer/step-details';
import { messageWaitsWithReach } from './message-reach';
import { terminatedSteps, timedActivations } from './run-closing-records';
import {
  type DecisionParams,
  decisionRecords,
  exitsOf,
  isDecision,
} from './run-decisions';
import { type EventRecord, eventRecords } from './run-event-records';
import {
  addBoundaries,
  addCompensation,
  addMessageWait,
  addSignalSubscription,
  addWaitMarks,
  emptyWaitMarks,
  type WaitMarks,
} from './run-wait-marks';
import { startRaceRecords } from './start-race-records';

function textOf(value: unknown): string {
  return isFilledText(value) ? value : '';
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
  /** Os eventos de borda do desenho, que dizem qual deles a pessoa acionou; sem eles, o registro só diz que a etapa saiu. */
  readonly boundaries?: BoundaryNames;
  /** As definições da versão, que dizem a quais esperas cada mensagem chega; sem elas, a uma só. */
  readonly declarations?: Declarations;
  /** Os incidentes abertos da execução, que dão a causa das etapas paradas; sem eles, as etapas ficam com o texto geral. */
  readonly incidents?: readonly IncidentData[];
  /** As execuções filhas da execução, que dão o estado de cada filha esperada; sem elas, o painel mostra só o link. */
  readonly children?: readonly RunData[];
}

interface MarksDraft extends WaitMarks {
  readonly states: Map<string, StepState>;
  readonly takenExits: Set<string>;
  readonly names: Map<string, string>;
  readonly events: Map<string, RunEvent[]>;
  /** Os itens do "para cada" em curso, pelo endereço da etapa, um por ativação. */
  readonly items: Map<string, CollectionItem[]>;
  readonly progress?: ReadonlyMap<string, StepProgress>;
}

interface AddDecidedParams extends DecisionParams {
  readonly draft: MarksDraft;
}

function addDecided({ draft, entry, boundaries, timers }: AddDecidedParams) {
  const stepRef = textOf(entry.body.step);
  if (stepRef === '') {
    return;
  }
  draft.states.set(stepRef, 'done');
  draft.names.set(stepRef, textOf(entry.body.stepName) || stepRef);
  for (const exitId of exitsOf(entry)) {
    draft.takenExits.add(exitKey({ stepRef, exitId }));
  }
  addRecords(draft, decisionRecords({ entry, boundaries, timers }));
}

/** Leva os registros à etapa e à borda deles, sem mudar o estado delas. */
function addRecords(draft: MarksDraft, records: readonly EventRecord[]) {
  for (const { stepRef, name, event } of records) {
    if (!draft.names.has(stepRef)) {
      draft.names.set(stepRef, name);
    }
    const events = draft.events.get(stepRef) ?? [];
    events.push(event);
    draft.events.set(stepRef, events);
  }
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

interface ListeningStep {
  readonly step: string;
  readonly stepName: string;
}

// WHY: o subprocesso embutido escuta e espera pelas bordas sem estar entre as etapas em curso; sem o nome aqui, ele
// ficaria sem detalhes no painel do bloco.
function nameListeningStep(
  draft: MarksDraft,
  { step, stepName }: ListeningStep,
) {
  if (!draft.names.has(step)) {
    draft.names.set(step, stepName);
  }
}

interface AddListeningParams {
  readonly draft: MarksDraft;
  readonly run: RunData;
  readonly declarations: Declarations;
}

function addListening({ draft, run, declarations }: AddListeningParams) {
  for (const subscription of run.signalSubscriptions) {
    addSignalSubscription(draft, subscription);
    nameListeningStep(draft, subscription);
  }
  for (const wait of messageWaitsWithReach({ run, declarations })) {
    addMessageWait(draft, wait);
    nameListeningStep(draft, wait);
  }
}

interface NameStepsParams {
  readonly draft: MarksDraft;
  readonly steps: readonly DocumentStep[];
}

/**
 * A etapa marcada sem nome do `run` (o início, uma junção, uma decisão automática, o subprocesso que só tem eventos de
 * borda armados) leva o nome do desenho.
 */
function nameMarkedSteps({ draft, steps }: NameStepsParams) {
  const labels = new Map<string, string>();
  for (const step of steps) {
    labels.set(step.stepRef, step.label.trim() || UNNAMED_STEP);
  }
  for (const stepRef of [...draft.states.keys(), ...draft.boundaries.keys()]) {
    if (!draft.names.has(stepRef)) {
      draft.names.set(stepRef, labels.get(stepRef) ?? stepRef);
    }
  }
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
      progress: draft.progress?.get(stepRef),
      waitsPerson: draft.personWaits.has(stepRef) ? true : undefined,
      timerDueAts: nearestFirst(draft.timerDueAts.get(stepRef)),
      boundaries: draft.boundaries.get(stepRef),
      signalWaits: draft.signalWaits.get(stepRef),
      signalSubscriptions: draft.signalSubscriptions.get(stepRef),
      messageWaits: draft.messageWaits.get(stepRef),
      incidentWaits: draft.incidentWaits.get(stepRef),
      childWaits: draft.childWaits.get(stepRef),
      activityWaits: draft.activityWaits.get(stepRef),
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
 * tocada. A atividade avulsa não tem bloco no desenho e fica de fora.
 */
export function runMarks({
  run,
  timeline,
  steps,
  boundaries = NO_BOUNDARIES,
  declarations = EMPTY_DECLARATIONS,
  incidents = [],
  children = [],
}: RunMarksParams): RunMarks {
  const draft: MarksDraft = {
    states: new Map(),
    takenExits: new Set(),
    names: new Map(),
    events: new Map(),
    items: new Map(),
    progress: run.stepStates?.progress,
    ...emptyWaitMarks(),
  };
  const incidentsOfRun = incidents.filter((item) => item.runId === run.runId);
  const oldestFirst = [...timeline].reverse();
  const timers = timedActivations(oldestFirst);
  const terminations = terminatedSteps(oldestFirst);
  for (const entry of oldestFirst) {
    if (isDecision(entry)) {
      addDecided({ draft, entry, boundaries, timers });
    }
    addRecords(draft, eventRecords(entry));
    addRecords(draft, startRaceRecords(entry));
    const terminated = terminations.get(entry);
    if (terminated !== undefined) {
      addRecords(draft, [terminated]);
    }
  }
  if (run.stepStates !== null) {
    applyStepStates(draft, run.stepStates);
  }
  for (const activation of run.activations) {
    if (activation.adHoc) {
      continue;
    }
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
    addWaitMarks({
      marks: draft,
      activation,
      incidents: incidentsOfRun,
      children,
    });
  }
  addListening({ draft, run, declarations });
  addBoundaries(draft, run);
  nameMarkedSteps({ draft, steps });
  return {
    states: draft.states,
    takenExits: draft.takenExits,
    progress: run.stepStates?.progress,
    details: withInstances({
      details: detailsOf(draft),
      open: run.activations,
    }),
  };
}
