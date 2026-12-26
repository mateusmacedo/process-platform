import type {
  DecisionTakenEffect,
  OpenStep,
  SimulationEffect,
  SimulationResult,
  StepResolvedEffect,
  SubprocessEnteredEffect,
  SubprocessFinishedEffect,
  TakenExit,
} from '@/shared/api/process-simulation-contract';
import type {
  EventRaceDecidedEffect,
  ProcessStartedEffect,
} from '@/shared/api/process-simulation-start-contract';
import type { CollectionItem } from '@/shared/process/collection-item';
import { raceLossText } from '@/shared/process/event-race-text';
import { startEventText } from '@/shared/process/start-text';
import type { DataEntry, RunEvent } from '@/shared/process/step-marks';
import type { UnknownRecord } from '@/shared/process/stored-values';
import { terminationDetails } from '@/shared/process/termination-text';

import { triggeredReason } from './simulation-boundary-text';
import { escalationLabel, mismatchDetail } from './simulation-event-text';
import { repetitionDetail } from './simulation-repetition-text';
import {
  cycleStopDetail,
  errorLabel,
  loopPassDetail,
  shown,
  terminationCounts,
} from './simulation-trail-text';
import { withInstances } from './step-instances';
import type { DocumentStep } from './viewer/document-steps';
import { type StepDetails, UNNAMED_STEP } from './viewer/step-details';

/**
 * WHY: a simulação não tem relógio; o painel só mostra a hora de um instante legível, então o registro fica sem ela.
 */
const NO_MOMENT = '';

/** Os efeitos da trilha que dizem respeito a uma etapa; o início e o fim do processo ficam de fora. */
type StepEffect = Extract<
  SimulationEffect,
  { readonly step: string; readonly name: string }
>;

/** A escuta de sinal e a espera de mensagem não trazem o nome da etapa e não são registros dela. */
function isStepEffect(effect: SimulationEffect): effect is StepEffect {
  return 'step' in effect && 'name' in effect;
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

/**
 * O efeito dito como registro da etapa; abrir a etapa, entrar ou sair do subprocesso e preencher uma chave de correlação,
 * que é da execução, não são registros.
 */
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
    case 'boundary-triggered': {
      const detail = `${effect.exceptionName} ${triggeredReason(effect)}`;
      return { ...base, kind: 'boundary-triggered', detail };
    }
    case 'milestone-reached':
      return { ...base, kind: 'milestone', detail: effect.milestone };
    case 'loop-passed':
      return { ...base, kind: 'loop', detail: loopPassDetail(effect) };
    case 'cycle-stopped':
      return { ...base, kind: 'loop', detail: cycleStopDetail(effect) };
    case 'path-ended':
      return { ...base, kind: 'path-ended', detail: effect.outcome.label };
    case 'scope-terminated': {
      const detail = terminationDetails(terminationCounts(effect)).join(' ');
      return { ...base, kind: 'terminated', detail };
    }
    case 'node-problem':
      return { ...base, kind: 'rule', detail: effect.message };
    case 'error-thrown':
      return { ...base, kind: 'error-thrown', detail: errorLabel(effect) };
    case 'error-caught':
      return {
        ...base,
        kind: 'error-caught',
        detail: `pela borda ${effect.exceptionName}`,
      };
    case 'error-unresolved': {
      const detail = `${errorLabel(effect)} sem captura`;
      return { ...base, kind: 'rule', detail };
    }
    case 'escalation-thrown': {
      const detail = escalationLabel(effect);
      return { ...base, kind: 'escalation-thrown', detail };
    }
    case 'escalation-caught': {
      const detail = `pela borda ${effect.exceptionName}`;
      return { ...base, kind: 'escalation-caught', detail };
    }
    case 'escalation-unresolved': {
      const detail = escalationLabel(effect);
      return { ...base, kind: 'escalation-unresolved', detail };
    }
    case 'signal-thrown':
      return { ...base, kind: 'signal-thrown', detail: effect.signalName };
    case 'signal-caught': {
      const detail = `${effect.signalName} pela borda ${effect.exceptionName}`;
      return { ...base, kind: 'signal-caught', detail };
    }
    case 'message-sent':
      return { ...base, kind: 'message-sent', detail: effect.messageName };
    case 'message-caught': {
      const detail = `${effect.messageName} pela borda ${effect.exceptionName}`;
      return { ...base, kind: 'message-caught', detail };
    }
    case 'message-mismatched':
      return { ...base, kind: 'rule', detail: mismatchDetail(effect) };
    case 'repetition-started':
    case 'repetition-ended':
    case 'repetition-problem':
    case 'repetition-stopped':
      return { ...base, kind: 'repetition', detail: repetitionDetail(effect) };
    case 'event-race-decided':
      return { ...base, kind: 'race-won', detail: effect.winnerName };
    case 'correlation-updated':
    case 'step-opened':
    case 'subprocess-entered':
    case 'subprocess-finished':
      return null;
  }
}

/** Um registro com o endereço da etapa em que ele aparece. */
interface StepRecord extends RunEvent {
  readonly stepRef: string;
}

/** O registro no Início por onde o processo começou, com o evento que o disparou. */
function startRecords({ at }: ProcessStartedEffect): readonly StepRecord[] {
  if (at === undefined) {
    return [];
  }
  const { step, name, event } = at;
  const detail = event && startEventText(event);
  return [
    { at: NO_MOMENT, kind: 'started', stepRef: step, label: name, detail },
  ];
}

/** O registro em cada etapa que saiu da espera porque outra ocorreu primeiro. */
function lossRecords(effect: EventRaceDecidedEffect): readonly StepRecord[] {
  const detail = raceLossText(effect.winnerName);
  return effect.lost.map(({ step, name }) => ({
    at: NO_MOMENT,
    kind: 'race-lost',
    stepRef: step,
    label: name,
    detail,
  }));
}

/** Os registros que o efeito deixa em outras etapas, e não na que o traz. */
function recordsElsewhere(effect: SimulationEffect): readonly StepRecord[] {
  if (effect.type === 'process-started') {
    return startRecords(effect);
  }
  return effect.type === 'event-race-decided' ? lossRecords(effect) : [];
}

function tracesOf(
  trail: readonly SimulationEffect[],
): ReadonlyMap<string, StepTrace> {
  const traces = new Map<string, StepTrace>();
  const traceOf = (stepRef: string): StepTrace => {
    const trace = traces.get(stepRef) ?? { events: [] };
    traces.set(stepRef, trace);
    return trace;
  };
  for (const effect of trail) {
    for (const record of recordsElsewhere(effect)) {
      traceOf(record.stepRef).events.push(record);
    }
    if (!isStepEffect(effect)) {
      continue;
    }
    const trace = traceOf(effect.step);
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
  readonly step: DocumentStep;
  readonly trace: StepTrace;
}

/** O que a etapa deixou para as seguintes, na ordem em que o painel de uma execução mostra: entrada, dados, caminho e observação. */
function entriesOf(params: Readonly<EntriesParams>): DataEntry[] {
  const { step, trace } = params;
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
    const label = step.kind === 'approval' ? 'Parecer' : 'Observação';
    entries.push({ label, value: note });
  }
  return entries;
}

/** Os itens do "para cada" que as fichas abertas resolvem, pelo endereço da etapa. */
function openItemsOf(open: readonly OpenStep[]): Map<string, CollectionItem[]> {
  const items = new Map<string, CollectionItem[]>();
  for (const token of open) {
    if (token.item !== undefined) {
      const stepItems = items.get(token.step) ?? [];
      stepItems.push(token.item);
      items.set(token.step, stepItems);
    }
  }
  return items;
}

export interface SimulationStepDetailsParams {
  /** As etapas do desenho que foi simulado: de onde vêm os endereços e os nomes delas. */
  readonly steps: readonly DocumentStep[];
  readonly result: SimulationResult;
}

/**
 * Os detalhes de cada etapa do roteiro, inclusive as de dentro dos subprocessos, lidos da resposta do serviço: o
 * estado de `states`, os dados e os registros da trilha e os itens do "para cada" abertos. É o que o painel do
 * visualizador mostra, o mesmo de uma execução.
 */
export function simulationStepDetails(
  params: Readonly<SimulationStepDetailsParams>,
): ReadonlyMap<string, StepDetails> {
  const { steps, result } = params;
  const traces = tracesOf(result.trail);
  const items = openItemsOf(result.open);
  const details = new Map<string, StepDetails>();
  for (const step of steps) {
    const { stepRef } = step;
    const trace = traces.get(stepRef) ?? { events: [] };
    details.set(stepRef, {
      stepRef,
      name: step.label.trim() || UNNAMED_STEP,
      state: result.states.get(stepRef),
      entries: entriesOf({ step, trace }),
      events: trace.events,
      openItems: items.get(stepRef),
      progress: result.progress?.get(stepRef),
    });
  }
  return withInstances({ details, open: result.open });
}
