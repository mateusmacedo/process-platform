/**
 * A definição de tempo de um evento: um só entre a data, a duração e a repetição, em ISO 8601 ou numa expressão que o
 * calcula quando a atividade começa.
 */

import type { Duration } from './blocks';
import type { TimerEventDefinition } from './declarations';
import { DEFAULT_DURATION } from './fields';
import {
  durationText,
  isMoment,
  momentText,
  readDurationFields,
  writeDuration,
} from './iso-time';
import { tomorrowMorning, untilWithOffset } from './timer-until';

/** Como o tempo é dito: numa data, depois de uma duração ou de tempos em tempos. */
export type TimerKind = 'date' | 'duration' | 'cycle';

type TimeMember = 'timeDate' | 'timeDuration' | 'timeCycle';

const TIME_MEMBERS: Readonly<Record<TimerKind, TimeMember>> = {
  duration: 'timeDuration',
  date: 'timeDate',
  cycle: 'timeCycle',
};

const KINDS = Object.keys(TIME_MEMBERS) as readonly TimerKind[];

export type TimerTimes = Readonly<
  Partial<Record<TimeMember, string | null>>
> & {
  readonly timeZone?: string | null;
};

export interface TimerTime {
  readonly kind: TimerKind;
  /** O texto em ISO 8601 ou a expressão, como o documento o guarda. */
  readonly text: string;
}

/** O tempo da definição; com mais de um, o que só um documento importado traz, vale o primeiro. */
export function timerTime(times: TimerTimes): TimerTime | undefined {
  for (const kind of KINDS) {
    const text = times[TIME_MEMBERS[kind]];
    if (text !== undefined && text !== null) {
      return { kind, text };
    }
  }
  return undefined;
}

/** A definição só com o tempo dado: os outros dois saem, porque ela aceita um só. */
export function withTimerTime(
  definition: TimerEventDefinition,
  { kind, text }: TimerTime,
): TimerEventDefinition {
  const {
    timeDate: _date,
    timeDuration: _duration,
    timeCycle: _cycle,
    ...rest
  } = definition;
  return { ...rest, [TIME_MEMBERS[kind]]: text };
}

/** A repetição como os campos a mostram: o intervalo e, quando ela acaba, o total de vezes. */
export interface CycleFields {
  readonly every: Duration;
  readonly times?: number;
}

const CYCLE = /^R(\d{0,6})\/([^/]+)(?:\/([^/]+))?$/;

/** O maior total de vezes que o `process` lê. */
export const MAX_CYCLE_TIMES = 999_999;

/** Os campos da repetição; `null` com início, com fim ou com um intervalo que eles não dizem sem perda. */
export function readCycleFields(text: string): CycleFields | null {
  const [, times = '', interval = '', bound] = CYCLE.exec(text.trim()) ?? [];
  const every = readDurationFields(interval);
  if (every === null || bound !== undefined || Number(times || 1) < 1) {
    return null;
  }
  return times === '' ? { every } : { every, times: Number(times) };
}

export function writeCycle({ every, times }: CycleFields): string {
  return `R${times ?? ''}/${writeDuration(every)}`;
}

function timesText(times: string): string {
  if (times === '') {
    return '';
  }
  return Number(times) === 1 ? ', 1 vez' : `, ${Number(times)} vezes`;
}

/** A repetição como a pessoa lê; `null` quando o texto não é um ciclo. */
export function cycleText(text: string, timeZone?: string): string | null {
  const match = CYCLE.exec(text.trim());
  if (match === null) {
    return null;
  }
  const [, times = '', left = '', right = ''] = match;
  const count = timesText(times);
  const every = durationText(left);
  const start = momentText(left, timeZone);
  const end = momentText(right, timeZone);
  if (every !== null && right === '') {
    return `a cada ${every}${count}`;
  }
  if (every !== null && end !== null) {
    return `a cada ${every}${count}, até ${end}`;
  }
  const following = durationText(right);
  if (start !== null && following !== null) {
    return `a cada ${following}${count}, a partir de ${start}`;
  }
  return start === null || end === null
    ? null
    : `de ${start} a ${end}, e no mesmo intervalo${count}`;
}

const EXPRESSION_LEAD: Readonly<Record<TimerKind, string>> = {
  duration: 'após',
  date: 'em',
  cycle: 'a cada',
};

/** O tempo escrito em ISO 8601 como a pessoa lê; `null` quando ele é uma expressão. */
export function readableTime(
  { kind, text }: TimerTime,
  timeZone?: string,
): string | null {
  if (kind === 'cycle') {
    return cycleText(text, timeZone);
  }
  const reading =
    kind === 'date' ? momentText(text, timeZone) : durationText(text);
  return reading === null ? null : `${EXPRESSION_LEAD[kind]} ${reading}`;
}

/** O tempo em poucas palavras, "após 2 dias"; a expressão aparece como foi escrita. */
export function timerText(times: TimerTimes): string {
  const time = timerTime(times);
  if (time === undefined || time.text.trim() === '') {
    return 'sem tempo escolhido';
  }
  const timeZone = times.timeZone ?? undefined;
  const reading =
    readableTime(time, timeZone) ??
    `${EXPRESSION_LEAD[time.kind]} ${time.text.trim()}`;
  return timeZone === undefined ? reading : `${reading} (${timeZone})`;
}

/**
 * O que a espera do fluxo aguarda, no cartão do bloco; vazio enquanto ninguém escolheu o tempo. No meio do fluxo, a
 * repetição vence uma vez só, na próxima ocorrência dela.
 */
export function flowTimerText(times: TimerTimes): string {
  const time = timerTime(times);
  const text = time?.text.trim() ?? '';
  if (time === undefined || text === '') {
    return '';
  }
  switch (time.kind) {
    case 'date':
      return `Até ${momentText(text) ?? text}`;
    case 'duration':
      return `Espera ${durationText(text) ?? text}`;
    case 'cycle':
      return `Espera a próxima vez: ${timerText(times)}`;
  }
}

/** Os campos de data, de quantidade e de repetição dizem o tempo inteiro, sem perda. */
export function fitsFields({ kind, text }: TimerTime): boolean {
  switch (kind) {
    case 'date':
      return isMoment(text);
    case 'duration':
      return readDurationFields(text) !== null;
    case 'cycle':
      return readCycleFields(text) !== null;
  }
}

/** O tempo com que cada jeito de dizer começa: uma hora, amanhã às 09:00 ou a cada hora, sem fim. */
export function startingTime(kind: TimerKind): TimerTime {
  switch (kind) {
    case 'date':
      return { kind, text: untilWithOffset(tomorrowMorning()) };
    case 'duration':
      return { kind, text: writeDuration(DEFAULT_DURATION) };
    case 'cycle':
      return { kind, text: writeCycle({ every: DEFAULT_DURATION }) };
  }
}

/** Uma definição de tempo nova, que já nasce com um tempo para a pessoa ajustar. */
export function newTimerDefinition(id: string): TimerEventDefinition {
  return withTimerTime({ id, type: 'timer' }, startingTime('duration'));
}
