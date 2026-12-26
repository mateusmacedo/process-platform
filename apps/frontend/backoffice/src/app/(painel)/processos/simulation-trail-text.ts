import type {
  CycleStoppedEffect,
  LoopPassedEffect,
  ResolvedBy,
  SimulationEffect,
  StepWaiting,
  TakenExit,
} from '@/shared/api/process-simulation-contract';
import type { ErrorOrigin } from '@/shared/api/process-simulation-error-contract';
import type { ScopeTerminatedEffect } from '@/shared/api/process-simulation-flow-contract';
import type { ProcessStartedEffect } from '@/shared/api/process-simulation-start-contract';
import { reachText } from '@/shared/process/boundary-text';
import { raceLostDetails, raceWonText } from '@/shared/process/event-race-text';
import { startedBy } from '@/shared/process/start-text';
import type { UnknownRecord } from '@/shared/process/stored-values';
import {
  type TerminationCounts,
  terminationDetails,
  terminationText,
} from '@/shared/process/termination-text';
import { storedText } from '@/shared/process/value-text';

import type { Declarations } from './model/declarations';
import {
  boundaryLineOf,
  type TrailNames,
  trailNames,
} from './simulation-boundary-text';
import { eventLineOf } from './simulation-event-text';
import { repetitionLine } from './simulation-repetition-text';

/** Uma linha da trilha: o que aconteceu e os detalhes dela (valores, condição, observação). */
export interface TrailLine {
  /** A posição na trilha com o tipo, estável porque a trilha só cresce no fim. */
  readonly key: string;
  readonly text: string;
  readonly details: readonly string[];
}

const WAITING_TEXT: Readonly<Record<StepWaiting, string>> = {
  person: 'espera uma pessoa',
  activity: 'espera o resultado da atividade',
  message: 'espera uma mensagem',
  time: 'espera o prazo',
};

const RESOLVED_BY_TEXT: Readonly<Record<ResolvedBy, string>> = {
  person: 'por uma pessoa',
  activity: 'pelo resultado da atividade',
  deadline: 'pelo prazo vencido',
  message: 'pela mensagem recebida',
  signal: 'pelo sinal recebido',
  engine: 'pelo próprio processo',
};

function passesText(count: number): string {
  return count === 1 ? '1 passagem' : `${count} passagens`;
}

/** A passagem pelo Laço em poucas palavras: "passagem 2 de 3" ou "limite atingido depois de 3 passagens". */
export function loopPassDetail(effect: LoopPassedEffect): string {
  if (effect.exhausted) {
    return `limite atingido depois de ${passesText(effect.maxPasses)}`;
  }
  return `passagem ${effect.pass} de ${effect.maxPasses}`;
}

function loopPassLine(effect: LoopPassedEffect): string {
  const exit = effect.exhausted ? 'Limite atingido' : 'Repetir';
  return `${effect.name}: ${loopPassDetail(effect)}, segue por ${exit}.`;
}

/** A parada do ciclo em poucas palavras: "ciclo parado depois de 100 passagens". */
export function cycleStopDetail({ maxPasses }: CycleStoppedEffect): string {
  return `ciclo parado depois de ${passesText(maxPasses)}`;
}

const ORIGIN_TEXT: Readonly<Record<ErrorOrigin, string>> = {
  event: 'pelo fim',
  activity: 'pela atividade',
  child: 'pelo subprocesso chamado',
};

export interface ErrorNameParams {
  readonly errorName: string;
  readonly errorCode: string | null;
}

/** O erro pelo nome, com o código quando ele diz algo a mais. */
export function errorLabel(params: ErrorNameParams): string {
  const { errorName, errorCode } = params;
  return errorCode === null || errorCode === errorName
    ? errorName
    : `${errorName} (${errorCode})`;
}

function exitNames(exits: readonly TakenExit[]): string {
  return exits.map((exit) => exit.name).join(', ');
}

function conditionDetails(exits: readonly TakenExit[]): string[] {
  const details: string[] = [];
  for (const exit of exits) {
    if (exit.condition !== null) {
      details.push(`Condição de ${exit.name}: ${exit.condition}`);
    }
  }
  return details;
}

/** O valor como a execução o mostra; o que ficou sem valor aparece como "vazio". */
export function shown(value: unknown): string {
  return value === null || value === undefined
    ? 'vazio'
    : storedText({ value });
}

function valueDetails(values: UnknownRecord): string[] {
  return Object.entries(values).map(
    ([name, value]) => `${name}: ${shown(value)}`,
  );
}

function noteDetails(note: string | null): string[] {
  return note === null ? [] : [`Observação: ${note}`];
}

interface Line {
  readonly text: string;
  readonly details?: readonly string[];
}

interface LineParams {
  readonly effect: SimulationEffect;
  readonly declarations: Declarations;
  readonly names: TrailNames;
}

/** Os números do término na trilha, na forma que o texto comum lê. */
export function terminationCounts(
  effect: ScopeTerminatedEffect,
): TerminationCounts {
  return {
    steps: effect.cancelledSteps,
    items: effect.cancelledItems,
    activities: effect.cancelledActivities.length,
    arrivals: effect.droppedArrivals,
  };
}

function startedLine({ at }: ProcessStartedEffect): string {
  const by = startedBy({ startName: at?.name, event: at?.event });
  return `Processo iniciado${by}.`;
}

interface TerminationLineParams {
  readonly effect: ScopeTerminatedEffect;
  readonly names: TrailNames;
}

function terminationLine({ effect, names }: TerminationLineParams): Line {
  const { scope } = effect;
  return {
    text: terminationText({
      end: effect.name,
      scope: scope === null ? undefined : (names.steps.get(scope) ?? scope),
    }),
    details: terminationDetails(terminationCounts(effect)),
  };
}

function lineOf({ effect, declarations, names }: LineParams): Line {
  switch (effect.type) {
    case 'process-started':
      return { text: startedLine(effect) };
    case 'event-race-decided':
      return {
        text: `${effect.name}: ${raceWonText(effect.winnerName)}.`,
        details: raceLostDetails(effect.lost.map(({ name }) => name)),
      };
    case 'step-opened':
      return {
        text: `${effect.name}: etapa aberta, ${WAITING_TEXT[effect.waiting]}.`,
      };
    case 'step-resolved': {
      const via =
        effect.exits.length === 0
          ? ''
          : `, seguindo por ${exitNames(effect.exits)}`;
      return {
        text: `${effect.name}: concluída ${RESOLVED_BY_TEXT[effect.by]}${via}.`,
        details: [
          ...effect.entries.map((entry) => `${entry.label}: ${entry.text}`),
          ...noteDetails(effect.note),
        ],
      };
    }
    case 'decision-taken': {
      const text = effect.byDefault
        ? `${effect.name}: nenhuma condição valeu, seguiu pelo caminho padrão ${exitNames(effect.exits)}.`
        : `${effect.name}: seguiu por ${exitNames(effect.exits)}.`;
      return { text, details: conditionDetails(effect.exits) };
    }
    case 'decision-left-to-person':
      return { text: `${effect.name}: ${effect.reason}` };
    case 'exception-raised': {
      const origin = effect.byPerson ? ' por uma pessoa' : '';
      return {
        text: `${effect.name}: evento de borda ${effect.exceptionName} acionado${origin}; ${reachText(effect.interrupting)}.`,
        details: noteDetails(effect.note),
      };
    }
    case 'boundary-timer-armed':
    case 'boundary-timer-carried':
    case 'boundary-triggered':
      return boundaryLineOf({ effect, names });
    case 'subprocess-entered':
      return {
        text: `${effect.name}: entrou no subprocesso.`,
        details: valueDetails(effect.inputs),
      };
    case 'subprocess-finished':
      return {
        text: `${effect.name}: subprocesso concluído.`,
        details: valueDetails(effect.outputs),
      };
    case 'milestone-reached':
      return { text: `${effect.name}: marco ${effect.milestone} alcançado.` };
    case 'loop-passed':
      return { text: loopPassLine(effect) };
    case 'cycle-stopped':
      return {
        text: `${effect.name}: ${cycleStopDetail(effect)}; na execução, abre uma intervenção.`,
      };
    case 'path-ended':
      return {
        text: `${effect.name}: caminho encerrado, ${effect.outcome.label}.`,
      };
    case 'scope-terminated':
      return terminationLine({ effect, names });
    case 'process-finished':
      return { text: `Fim do processo: ${effect.outcome.label}.` };
    case 'node-problem':
      return { text: `${effect.name}: ${effect.message}` };
    case 'error-thrown': {
      const origin = ORIGIN_TEXT[effect.origin];
      return {
        text: `${effect.name}: erro ${errorLabel(effect)} lançado ${origin}.`,
      };
    }
    case 'error-caught': {
      const code = effect.errorCode === null ? '' : ` ${effect.errorCode}`;
      return {
        text: `${effect.name}: erro${code} capturado pela borda ${effect.exceptionName}.`,
      };
    }
    case 'error-unresolved': {
      const next =
        effect.origin === 'activity'
          ? 'na execução, abre uma intervenção'
          : 'confirme o fim do caminho';
      return {
        text: `${effect.name}: erro ${errorLabel(effect)} sem captura; ${next}.`,
      };
    }
    case 'error-propagated':
      return {
        text: `Erro ${errorLabel(effect)} sem captura: sobe para o processo que chamou.`,
        details: valueDetails(effect.values),
      };
    case 'repetition-started':
    case 'repetition-ended':
    case 'repetition-problem':
    case 'repetition-stopped':
      return { text: repetitionLine(effect) };
    default: {
      const { text, values = {} } = eventLineOf({ effect, declarations });
      return { text, details: valueDetails(values) };
    }
  }
}

export interface TrailLinesParams {
  readonly trail: readonly SimulationEffect[];
  /** As definições do processo simulado, de onde saem os nomes que a trilha não traz. */
  readonly declarations: Declarations;
}

/** A trilha da simulação em linhas de texto PT-BR, na ordem em que as coisas aconteceram. */
export function trailLines({
  trail,
  declarations,
}: TrailLinesParams): readonly TrailLine[] {
  const names = trailNames(trail);
  return trail.map((effect, position) => {
    const { text, details = [] } = lineOf({ effect, declarations, names });
    return { key: `${position}:${effect.type}`, text, details };
  });
}
