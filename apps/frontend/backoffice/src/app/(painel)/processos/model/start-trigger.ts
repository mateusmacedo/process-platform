/**
 * O gatilho do Início: nenhum, que é o início manual ou por coluna, ou um evento, que começa o processo sozinho pelo
 * vínculo do quadro.
 *
 * NOTE: `trigger`, `schedule` e `triggerMessage` são de antes das definições de evento. O serviço ainda os lê, e um
 * Início só com eles não começa sozinho.
 */

import {
  isStartEventKind,
  type StartEventKind,
} from '@/shared/process/start-text';

import type { BlockData, Schedule } from './blocks';
import {
  type Declarations,
  definitionsOf,
  type EventDefinition,
  hasEventDefinitions,
} from './declarations';
import { formatSchedule } from './fields';
import {
  EVERY_MONTH,
  type StartTime,
  startingStartTime,
  startTimer,
  writeStartCycle,
} from './start-timer';
import { localDateTime } from './timer-until';

/** O que o seletor do gatilho oferece. */
export type StartChoice = 'none' | StartEventKind;

/** O gatilho em vigor; o do formato antigo não conta, porque não começa nada. */
export function startChoice(
  data: BlockData,
  declarations: Declarations,
): StartChoice {
  const [first] = definitionsOf(data, declarations);
  return first !== undefined && isStartEventKind(first.type)
    ? first.type
    : 'none';
}

/** O Início sem definição de evento: uma pessoa ou a coluna do quadro o começa. */
export function isPlainStart(data: BlockData): boolean {
  return !hasEventDefinitions(data);
}

/** O que o formato antigo guarda, em texto; `undefined` quando ele não guarda gatilho nenhum. */
export function oldTriggerText(data: BlockData): string | undefined {
  if (data.trigger === 'schedule') {
    return data.schedule === undefined
      ? 'Agendamento sem horário'
      : formatSchedule(data.schedule);
  }
  if (data.trigger === 'message') {
    const name = data.triggerMessage?.trim();
    return name ? `Ao receber: ${name}` : 'Mensagem sem nome';
  }
  return undefined;
}

const NO_OLD_TRIGGER = {
  trigger: undefined,
  schedule: undefined,
  triggerMessage: undefined,
} as const satisfies Partial<BlockData>;

const NO_EVENT = {
  eventDefinitions: undefined,
  eventDefinitionRefs: undefined,
  eventOutputs: undefined,
} as const satisfies Partial<BlockData>;

/** Sem gatilho, o Início fica como o que nasce no canvas. */
export function withoutTrigger(): Partial<BlockData> {
  return { ...NO_OLD_TRIGGER, ...NO_EVENT, trigger: 'manual' };
}

/** Só o gatilho antigo sai; as definições de evento ficam. */
export function withoutOldTrigger(): Partial<BlockData> {
  return NO_OLD_TRIGGER;
}

export function withStartEvent(
  definition: EventDefinition,
): Partial<BlockData> {
  return {
    ...NO_OLD_TRIGGER,
    ...NO_EVENT,
    eventDefinitions: [definition],
  };
}

export interface NewStartEventParams {
  readonly id: string;
  readonly kind: StartEventKind;
}

/** O evento com que o gatilho escolhido começa; o sinal e a mensagem esperam a escolha da declaração. */
export function newStartEvent({
  id,
  kind,
}: NewStartEventParams): EventDefinition {
  return kind === 'timer'
    ? startTimer({ id, time: startingStartTime('cycle') })
    : { id, type: kind };
}

interface ScheduledParams {
  readonly schedule: Schedule;
  readonly now: Date;
}

interface AtTimeParams {
  readonly day: Date;
  readonly time: string;
}

function atTime({ day, time }: AtTimeParams): Date {
  const [hours = 0, minutes = 0] = time.split(':').map(Number);
  const moment = new Date(day);
  moment.setHours(hours, minutes, 0, 0);
  return moment;
}

function dayFrom(now: Date, days: number): Date {
  const day = new Date(now);
  day.setDate(day.getDate() + days);
  return day;
}

interface MonthDayParams {
  readonly from: Date;
  /** Quantos meses depois do mês de `from`. */
  readonly months: number;
  /** O dia do mês; o 0 é o último do mês anterior. */
  readonly day: number;
}

function dayOfMonth({ from, months, day }: MonthDayParams): Date {
  return new Date(from.getFullYear(), from.getMonth() + months, day);
}

interface NextTimeParams extends ScheduledParams {
  /** O dia desta vez e o da seguinte, para quando o horário desta já passou. */
  readonly days: readonly [Date, Date];
}

function nextTime({ schedule, now, days }: NextTimeParams): Date {
  const [first, second] = days;
  const { time } = schedule;
  const moment = atTime({ day: first, time });
  return moment > now ? moment : atTime({ day: second, time });
}

/**
 * A primeira vez do último dia do mês.
 *
 * WHY: a repetição mensal conta do dia escrito nela, e só o dia 31 cai no fim de todo mês. Antes de um mês mais curto vem
 * sempre um de 31 dias, e o serviço não conta as vezes que ficaram antes da ativação.
 */
function endOfMonth(params: ScheduledParams): Date {
  const from = params.now;
  const end = nextTime({
    ...params,
    days: [
      dayOfMonth({ from, months: 1, day: 0 }),
      dayOfMonth({ from, months: 2, day: 0 }),
    ],
  });
  const { time } = params.schedule;
  return end.getDate() === 31
    ? end
    : atTime({ day: dayOfMonth({ from: end, months: 0, day: 0 }), time });
}

function firstTime(params: ScheduledParams): Date {
  const { schedule, now } = params;
  const { recurrence, weekday = 0, monthDay = 1 } = schedule;
  if (recurrence === 'weekly') {
    const ahead = (weekday - now.getDay() + 7) % 7;
    const days = [dayFrom(now, ahead), dayFrom(now, ahead + 7)] as const;
    return nextTime({ ...params, days });
  }
  if (recurrence !== 'monthly') {
    return nextTime({ ...params, days: [now, dayFrom(now, 1)] });
  }
  if (monthDay === 'last') {
    return endOfMonth(params);
  }
  const day = monthDay;
  return nextTime({
    ...params,
    days: [
      dayOfMonth({ from: now, months: 0, day }),
      dayOfMonth({ from: now, months: 1, day }),
    ],
  });
}

const INTERVALS = {
  daily: { amount: 1, unit: 'days' },
  weekly: { amount: 1, unit: 'weeks' },
  monthly: EVERY_MONTH,
} as const;

/** O agendamento antigo como data ou repetição, a partir da próxima vez dele. */
export function scheduledTime(params: ScheduledParams): StartTime {
  const { recurrence, date = '', time } = params.schedule;
  if (recurrence === 'once') {
    return { kind: 'date', text: `${date}T${time}` };
  }
  const first = localDateTime(firstTime(params));
  return {
    kind: 'cycle',
    text: writeStartCycle({ first, every: INTERVALS[recurrence] }),
  };
}

export interface StartConversion {
  readonly patch: Partial<BlockData>;
  /** O nome da mensagem a declarar no processo, quando ele não tem uma com esse nome. */
  readonly newMessage?: string;
}

export interface OldTriggerParams {
  readonly data: BlockData;
  readonly declarations: Declarations;
  /** O id da definição nova. */
  readonly id: string;
  readonly now: Date;
}

/** O gatilho antigo como definição de evento, que é o que começa o processo sozinho. */
export function convertedTrigger({
  data,
  declarations,
  id,
  now,
}: OldTriggerParams): StartConversion {
  if (data.trigger === 'schedule') {
    const time =
      data.schedule === undefined
        ? startingStartTime('cycle')
        : scheduledTime({ schedule: data.schedule, now });
    return { patch: withStartEvent(startTimer({ id, time })) };
  }
  const name = data.triggerMessage?.trim() ?? '';
  const message = declarations.messages.find(
    (declared) => declared.name.trim() === name,
  );
  if (message !== undefined && name !== '') {
    const definition = { id, type: 'message', messageRef: message.id } as const;
    return { patch: withStartEvent(definition) };
  }
  const patch = withStartEvent({ id, type: 'message' });
  return name === '' ? { patch } : { patch, newMessage: name };
}
