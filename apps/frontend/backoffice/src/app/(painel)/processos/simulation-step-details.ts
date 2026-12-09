import type {
  DecisionTakenEffect,
  SimulationEffect,
  SimulationResult,
  StepResolvedEffect,
  SubprocessEnteredEffect,
  SubprocessFinishedEffect,
  TakenExit,
} from '@/shared/api/process-simulation-contract';
import { allPlaces, type Place } from '@/shared/process/engine-places';
import type { ProcessPlan, StepRef } from '@/shared/process/plan';
import type { RunEvent } from '@/shared/process/run';
import type { DataEntry } from '@/shared/process/run-data-view';
import type { UnknownRecord } from '@/shared/process/stored-values';

import { shown } from './simulation-trail-text';
import { type StepDetails, UNNAMED_STEP } from './viewer/step-details';

/**
 * WHY: a simulação não tem relógio; o painel só mostra a hora de um instante legível, então o registro fica sem ela.
 */
const NO_MOMENT = '';

/** Os efeitos da trilha que dizem respeito a uma etapa; o início e o fim do processo ficam de fora. */
type StepEffect = Extract<SimulationEffect, { readonly step: string }>;

function isStepEffect(effect: SimulationEffect): effect is StepEffect {
  return 'step' in effect;
}

/** O que a trilha da simulação guardou de uma etapa: os últimos efeitos de cada tipo que dão dado, e os registros. */
interface StepTrace {
  entered?: SubprocessEnteredEffect;
  finished?: SubprocessFinishedEffect;
  resolved?: StepResolvedEffect;
  decided?: DecisionTakenEffect;
  readonly events: RunEvent[];
}

function exitNames(exits: readonly TakenExit[]): string {
  return exits.map((exit) => exit.name).join(', ');
}

/** O efeito dito como registro da etapa; abrir a etapa e entrar ou sair do subprocesso não são registros. */
function eventOf(effect: StepEffect): RunEvent | null {
  const base = { at: NO_MOMENT, stepRef: effect.step, label: effect.name };
  switch (effect.type) {
    case 'step-resolved':
      return { ...base, kind: 'step', note: effect.note ?? undefined };
    case 'decision-taken': {
      const names = exitNames(effect.exits);
      const detail = effect.byDefault ? `${names} (caminho padrão)` : names;
      return { ...base, kind: 'choice', detail };
    }
    case 'decision-left-to-person':
      return { ...base, kind: 'rule', detail: effect.reason };
    case 'exception-raised':
      return {
        ...base,
        kind: 'event',
        detail: effect.exceptionName,
        note: effect.note ?? undefined,
      };
    case 'milestone-reached':
      return { ...base, kind: 'milestone', detail: effect.milestone };
    case 'path-ended':
      return { ...base, kind: 'path-ended', detail: effect.outcome.label };
    case 'node-problem':
      return { ...base, kind: 'rule', detail: effect.message };
    case 'step-opened':
    case 'subprocess-entered':
    case 'subprocess-finished':
      return null;
  }
}

function tracesOf(
  trail: readonly SimulationEffect[],
): ReadonlyMap<StepRef, StepTrace> {
  const traces = new Map<StepRef, StepTrace>();
  for (const effect of trail) {
    if (!isStepEffect(effect)) {
      continue;
    }
    const trace = traces.get(effect.step) ?? { events: [] };
    traces.set(effect.step, trace);
    switch (effect.type) {
      case 'subprocess-entered':
        trace.entered = effect;
        break;
      case 'subprocess-finished':
        trace.finished = effect;
        break;
      case 'step-resolved':
        trace.resolved = effect;
        break;
      case 'decision-taken':
        trace.decided = effect;
        break;
    }
    const event = eventOf(effect);
    if (event !== null) {
      trace.events.push(event);
    }
  }
  return traces;
}

interface RecordEntriesParams {
  readonly values: UnknownRecord;
  /** Texto antes do nome do dado, como "Entrada: ". */
  readonly prefix: string;
}

function recordEntries(params: Readonly<RecordEntriesParams>): DataEntry[] {
  const { values, prefix } = params;
  const entries: DataEntry[] = [];
  for (const [name, value] of Object.entries(values)) {
    entries.push({ label: `${prefix}${name}`, value: shown(value) });
  }
  return entries;
}

function followedExits(trace: StepTrace): readonly TakenExit[] {
  const resolved = trace.resolved?.exits ?? [];
  return resolved.length > 0 ? resolved : (trace.decided?.exits ?? []);
}

interface EntriesParams {
  readonly place: Place;
  readonly trace: StepTrace;
}

/** O que a etapa deixou para as seguintes, na ordem em que o painel de uma execução mostra: entrada, dados, caminho e observação. */
function entriesOf(params: Readonly<EntriesParams>): DataEntry[] {
  const { place, trace } = params;
  const entries: DataEntry[] = [];
  if (trace.entered) {
    entries.push(
      ...recordEntries({ values: trace.entered.inputs, prefix: 'Entrada: ' }),
    );
  }
  for (const entry of trace.resolved?.entries ?? []) {
    entries.push({ label: entry.label, value: entry.text });
  }
  if (trace.finished) {
    entries.push(
      ...recordEntries({ values: trace.finished.outputs, prefix: '' }),
    );
  }
  const exits = followedExits(trace);
  if (exits.length > 0) {
    entries.push({ label: 'Caminho seguido', value: exitNames(exits) });
  }
  const note = trace.resolved?.note;
  if (note) {
    const label = place.step.kind === 'approval' ? 'Parecer' : 'Observação';
    entries.push({ label, value: note });
  }
  return entries;
}

export interface SimulationStepDetailsParams {
  /** O roteiro compilado do desenho que foi simulado: de onde vêm as etapas e os nomes delas. */
  readonly plan: ProcessPlan;
  readonly result: SimulationResult;
}

/**
 * Os detalhes de cada etapa do roteiro, inclusive as de dentro dos subprocessos, lidos da resposta do serviço: o
 * estado de `states`, e os dados e os registros da trilha. É o que o painel do visualizador mostra, o mesmo de uma
 * execução.
 */
export function simulationStepDetails(
  params: Readonly<SimulationStepDetailsParams>,
): ReadonlyMap<StepRef, StepDetails> {
  const { plan, result } = params;
  const traces = tracesOf(result.trail);
  const details = new Map<StepRef, StepDetails>();
  for (const place of allPlaces(plan)) {
    const { stepRef } = place;
    const trace = traces.get(stepRef) ?? { events: [] };
    details.set(stepRef, {
      stepRef,
      name: place.step.label.trim() || UNNAMED_STEP,
      state: result.states.get(stepRef),
      entries: entriesOf({ place, trace }),
      events: trace.events,
    });
  }
  return details;
}
