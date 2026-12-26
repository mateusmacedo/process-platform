/**
 * O tempo do Início: uma data ou uma repetição, com o horário no fuso escrito na definição. Uma duração não existe
 * aqui, porque antes de o processo começar não há de onde contá-la.
 */

import type { Duration } from './blocks';
import type { TimerEventDefinition } from './declarations';
import { isLocalMoment, readDurationFields, writeDuration } from './iso-time';
import {
  type TimerKind,
  type TimerTime,
  timerTime,
  withTimerTime,
} from './timer-definition';
import { tomorrowMorning } from './timer-until';

export type StartTimerKind = Exclude<TimerKind, 'duration'>;

export interface StartTime extends TimerTime {
  readonly kind: StartTimerKind;
}

/** O intervalo do calendário, que a quantidade de dias não diz sem perda. */
export const EVERY_MONTH = 'month';

/** A repetição do Início como os campos a mostram. */
export interface StartCycle {
  /** A primeira vez; sem ela, a contagem começa quando o vínculo é ativado. */
  readonly first?: string;
  readonly every: Duration | typeof EVERY_MONTH;
  /** O total de vezes, quando a repetição acaba. */
  readonly times?: number;
}

const MONTH = 'P1M';

const CYCLE = /^R(\d{0,6})\/(?:([^/]+)\/)?([^/]+)$/;

function readInterval(text: string): StartCycle['every'] | null {
  return text === MONTH ? EVERY_MONTH : readDurationFields(text);
}

/** Os campos da repetição; `null` quando ela tem o fim, um deslocamento ou um intervalo que eles não dizem sem perda. */
export function readStartCycle(text: string): StartCycle | null {
  const [, times = '', first, interval = ''] = CYCLE.exec(text.trim()) ?? [];
  const every = readInterval(interval);
  const readable = first === undefined || isLocalMoment(first);
  if (every === null || !readable || Number(times || 1) < 1) {
    return null;
  }
  return {
    ...(first !== undefined && { first }),
    every,
    ...(times !== '' && { times: Number(times) }),
  };
}

export function writeStartCycle({ first, every, times }: StartCycle): string {
  const interval = every === EVERY_MONTH ? MONTH : writeDuration(every);
  const start = first === undefined ? '' : `${first}/`;
  return `R${times ?? ''}/${start}${interval}`;
}

/** O tempo da definição; a duração, que só um documento importado traz, conta como falta. */
export function startTime(
  definition: TimerEventDefinition,
): StartTime | undefined {
  const time = timerTime(definition);
  if (time === undefined || time.kind === 'duration') {
    return undefined;
  }
  return { kind: time.kind, text: time.text };
}

/** Os campos dizem o tempo inteiro, sem perda. */
export function fitsStartFields({ kind, text }: StartTime): boolean {
  return kind === 'date' ? isLocalMoment(text) : readStartCycle(text) !== null;
}

const EVERY_DAY: Duration = { amount: 1, unit: 'days' };

/** O tempo com que cada jeito de dizer começa: amanhã às 09:00, uma vez ou todos os dias. */
export function startingStartTime(kind: StartTimerKind): StartTime {
  const first = tomorrowMorning();
  return kind === 'date'
    ? { kind, text: first }
    : { kind, text: writeStartCycle({ first, every: EVERY_DAY }) };
}

const UTC = 'UTC';

/** O fuso do navegador de quem edita, com que todo tempo de Início nasce. */
export function browserTimeZone(): string {
  return Intl.DateTimeFormat().resolvedOptions().timeZone || UTC;
}

/** Os fusos da base IANA que o navegador conhece, com o UTC e o que já está escrito. */
export function timeZoneOptions(current: string): readonly string[] {
  const known = new Set([UTC, ...Intl.supportedValuesOf('timeZone')]);
  return known.has(current) ? [...known] : [current, ...known];
}

export interface StartTimerParams {
  readonly id: string;
  readonly time: StartTime;
}

/** Uma definição de tempo do Início no fuso do navegador. */
export function startTimer({
  id,
  time,
}: StartTimerParams): TimerEventDefinition {
  return withTimerTime(
    { id, type: 'timer', timeZone: browserTimeZone() },
    time,
  );
}
