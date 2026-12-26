/**
 * A próxima vez de um Início por tempo, pela conta que o serviço faz: a data ocorre uma vez, e cada ocorrência da
 * repetição sai sempre do mesmo ponto de partida, no calendário do fuso escrito no desenho.
 *
 * NOTE: é a regra do `StartSchedule` e do `TimerCycle` do pacote `process-graph`. Nenhuma rota devolve a próxima vez;
 * quando uma devolver, esta conta sai.
 */

/** O tempo de um Início como o desenho o grava, em ISO 8601. */
export interface StartTimer {
  readonly timeDate?: string;
  readonly timeCycle?: string;
  /** O fuso da base IANA; sem ele, UTC. */
  readonly timeZone?: string;
}

export type NextStart =
  | { readonly kind: 'at'; readonly at: Date }
  /** A data já passou ou a repetição acabou. */
  | { readonly kind: 'over' }
  /** O tempo vem de uma expressão ou está escrito de um jeito que só o serviço calcula. */
  | { readonly kind: 'unknown' };

export interface NextStartParams {
  readonly timer: StartTimer;
  /** Quando o vínculo foi ativado: a repetição sem a primeira vez conta daqui. */
  readonly activatedAt: Date;
  readonly now: Date;
}

const UNKNOWN: NextStart = { kind: 'unknown' };
const OVER: NextStart = { kind: 'over' };
const UTC = 'UTC';

const SECOND = 1000;
const MINUTE = 60 * SECOND;
const HOUR = 60 * MINUTE;
const DAY = 24 * HOUR;
const MEAN_MONTH = 30.436875 * DAY;

const MOMENT =
  /^(\d{4}-\d\d-\d\dT\d\d:\d\d(?::\d\d(?:\.\d{1,9})?)?)(Z|[+-]\d\d:\d\d)?$/;
const CYCLE = /^R(\d{0,6})\/(?:([^/P]+)\/)?(P[^/]+)$/;
const SPAN =
  /^P(?=\d|T\d)(?:(\d+)Y)?(?:(\d+)M)?(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?$/;

type ZoneClock = Intl.DateTimeFormat;

/** O relógio do fuso; `null` quando o navegador não o conhece. */
function zoneClock(timeZone: string): ZoneClock | null {
  try {
    return new Intl.DateTimeFormat('en-US', {
      timeZone,
      hourCycle: 'h23',
      year: 'numeric',
      month: 'numeric',
      day: 'numeric',
      hour: 'numeric',
      minute: 'numeric',
      second: 'numeric',
    });
  } catch {
    return null;
  }
}

/** O horário de parede do fuso no instante dado, escrito como se fosse UTC. */
function wallAt(clock: ZoneClock, instant: number): number {
  const parts = new Map(
    clock
      .formatToParts(instant)
      .map(({ type, value }) => [type, Number(value)] as const),
  );
  const part = (type: Intl.DateTimeFormatPartTypes) => parts.get(type) ?? 0;
  return Date.UTC(
    part('year'),
    part('month') - 1,
    part('day'),
    part('hour'),
    part('minute'),
    part('second'),
  );
}

function offsetAt(clock: ZoneClock, instant: number): number {
  return wallAt(clock, instant) - Math.floor(instant / SECOND) * SECOND;
}

/**
 * O instante de um horário de parede do fuso.
 *
 * WHY: como no `java.time`, o horário que o relógio repete vale na primeira passagem, e o que ele pula avança o tanto
 * pulado; nos dois casos, a conta é com o deslocamento de antes da mudança.
 */
function instantOf(clock: ZoneClock, wall: number): number {
  const before = offsetAt(clock, wall - DAY);
  const after = offsetAt(clock, wall + DAY);
  const late = wall - after;
  const changed = offsetAt(clock, wall - before) !== before;
  return changed && offsetAt(clock, late) === after ? late : wall - before;
}

function readMoment(clock: ZoneClock, text: string): number | null {
  const [, local, offset] = MOMENT.exec(text) ?? [];
  if (local === undefined) {
    return null;
  }
  return offset === undefined
    ? instantOf(clock, Date.parse(`${local}Z`))
    : Date.parse(`${local}${offset}`);
}

interface Span {
  readonly months: number;
  readonly days: number;
  /** As horas, os minutos e os segundos, em milissegundos. */
  readonly clock: number;
}

function readSpan(text: string): Span | null {
  const match = SPAN.exec(text);
  if (match === null) {
    return null;
  }
  const [years, months, weeks, days, hours, minutes, seconds] = match
    .slice(1)
    .map((amount) => Number(amount ?? 0));
  return {
    months: years * 12 + months,
    days: weeks * 7 + days,
    clock: hours * HOUR + minutes * MINUTE + seconds * SECOND,
  };
}

interface Cycle {
  readonly origin: number;
  readonly span: Span;
  /** O número da primeira ocorrência: zero quando ela é o próprio ponto de partida. */
  readonly first: number;
  readonly last: number;
}

interface ReadCycleParams {
  readonly clock: ZoneClock;
  readonly text: string;
  readonly activatedAt: Date;
}

function readCycle(params: ReadCycleParams): Cycle | null {
  const { clock, text, activatedAt } = params;
  const [, times, start, interval = ''] = CYCLE.exec(text) ?? [];
  const span = readSpan(interval);
  const anchor = start === undefined ? null : readMoment(clock, start);
  const unread = start !== undefined && anchor === null;
  if (span === null || unread || lengthOf(span) < MINUTE) {
    return null;
  }
  const origin = anchor ?? activatedAt.getTime();
  if (Number.isNaN(origin)) {
    return null;
  }
  const first = anchor === null ? 1 : 0;
  const total = times === '' ? Number.POSITIVE_INFINITY : Number(times);
  return {
    origin,
    span,
    first,
    last: first + total - 1,
  };
}

/** O tamanho do intervalo, com o mês pela média do calendário. */
function lengthOf({ months, days, clock }: Span): number {
  return months * MEAN_MONTH + days * DAY + clock;
}

/** O horário de parede com os meses e os dias a mais; o dia que o mês não tem vira o último dele. */
function plusCalendar(wall: number, { months, days }: Span): number {
  const from = new Date(wall);
  const month = from.getUTCMonth() + months;
  const lastDay = new Date(
    Date.UTC(from.getUTCFullYear(), month + 1, 0),
  ).getUTCDate();
  const day = Math.min(from.getUTCDate(), lastDay);
  const time = wall - Math.floor(wall / DAY) * DAY;
  return Date.UTC(from.getUTCFullYear(), month, day) + time + days * DAY;
}

interface OccurrenceParams {
  readonly clock: ZoneClock;
  readonly cycle: Cycle;
  readonly index: number;
}

function occurrence({ clock, cycle, index }: OccurrenceParams): number {
  const { origin, span } = cycle;
  const elapsed = {
    months: span.months * index,
    days: span.days * index,
    clock: span.clock * index,
  };
  if (elapsed.months === 0 && elapsed.days === 0) {
    return origin + elapsed.clock;
  }
  const wall = plusCalendar(wallAt(clock, origin), elapsed);
  return instantOf(clock, wall) + elapsed.clock;
}

interface NextInCycleParams {
  readonly clock: ZoneClock;
  readonly cycle: Cycle;
  readonly now: Date;
}

/** A conta pelo tamanho médio do intervalo acha a vizinhança, e os passos acertam a exata. */
function nextInCycle({ clock, cycle, now }: NextInCycleParams): NextStart {
  const { origin, span, first, last } = cycle;
  const near = Math.floor((now.getTime() - origin) / lengthOf(span)) - 1;
  let index = Math.max(first, near);
  while (occurrence({ clock, cycle, index }) <= now.getTime()) {
    index += 1;
  }
  return index > last
    ? OVER
    : { kind: 'at', at: new Date(occurrence({ clock, cycle, index })) };
}

export function nextStart(params: NextStartParams): NextStart {
  const { timer, activatedAt, now } = params;
  const { timeDate, timeCycle, timeZone = UTC } = timer;
  const clock = zoneClock(timeZone);
  if (clock === null) {
    return UNKNOWN;
  }
  if (timeCycle !== undefined) {
    const cycle = readCycle({ clock, text: timeCycle, activatedAt });
    return cycle === null ? UNKNOWN : nextInCycle({ clock, cycle, now });
  }
  const at = readMoment(clock, timeDate ?? '');
  if (at === null) {
    return UNKNOWN;
  }
  return at > now.getTime() ? { kind: 'at', at: new Date(at) } : OVER;
}

/** A próxima vez em palavras, no fuso do desenho: "05/03/2026 às 09:00 (America/Sao_Paulo)". */
export function nextStartText(params: NextStartParams): string {
  const next = nextStart(params);
  if (next.kind === 'over') {
    return 'não há próxima vez: a data passou ou a repetição acabou';
  }
  if (next.kind === 'unknown') {
    return 'próxima vez calculada pelo serviço quando o vínculo é ativado';
  }
  const { timeZone = UTC } = params.timer;
  const day = next.at.toLocaleDateString('pt-BR', { timeZone });
  const time = next.at.toLocaleTimeString('pt-BR', {
    timeZone,
    hour: '2-digit',
    minute: '2-digit',
  });
  return `próxima vez prevista em ${day} às ${time} (${timeZone})`;
}
