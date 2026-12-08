/**
 * Tempo e estatística das métricas de engenharia: semanas em UTC (segunda a
 * domingo) e as medidas que o relatório usa.
 */

export const HOUR_MS = 3_600_000;
const WEEK_MS = 7 * 24 * HOUR_MS;
const MINUTE_MS = 60_000;

export function toTime(value) {
  return new Date(value).getTime();
}

export function hoursBetween(from, to) {
  return (toTime(to) - toTime(from)) / HOUR_MS;
}

export function minutesBetween(from, to) {
  return (toTime(to) - toTime(from)) / MINUTE_MS;
}

export function weekStart(date) {
  const day = new Date(date);
  const sinceMonday = (day.getUTCDay() + 6) % 7;
  return new Date(
    Date.UTC(
      day.getUTCFullYear(),
      day.getUTCMonth(),
      day.getUTCDate() - sinceMonday,
    ),
  );
}

/**
 * As últimas `count` semanas, da mais antiga à atual, que é parcial.
 */
export function lastWeeks(now, count) {
  const current = weekStart(now).getTime();
  return Array.from({ length: count }, (_, index) => {
    const start = new Date(current - (count - 1 - index) * WEEK_MS);
    return { start, end: new Date(start.getTime() + WEEK_MS) };
  });
}

export function inWeek(week, value) {
  if (!value) return false;
  const time = toTime(value);
  return time >= week.start.getTime() && time < week.end.getTime();
}

export function inWindow(weeks, value) {
  if (!value) return false;
  const time = toTime(value);
  return time >= weeks[0].start.getTime() && time < weeks.at(-1).end.getTime();
}

export function isoDay(date) {
  return new Date(date).toISOString().slice(0, 10);
}

export function weekLabel(week) {
  const [, month, day] = isoDay(week.start).split('-');
  return `${day}/${month}`;
}

export function earliest(dates) {
  if (dates.length === 0) return null;
  return dates.reduce((first, date) =>
    toTime(date) < toTime(first) ? date : first,
  );
}

export function round(value, digits = 1) {
  if (value === null || value === undefined || Number.isNaN(value)) {
    return null;
  }
  const factor = 10 ** digits;
  return Math.round(value * factor) / factor;
}

export function average(values) {
  if (values.length === 0) return null;
  return values.reduce((sum, value) => sum + value, 0) / values.length;
}

export function median(values) {
  if (values.length === 0) return null;
  const sorted = values.toSorted((a, b) => a - b);
  const middle = Math.floor(sorted.length / 2);
  if (sorted.length % 2 === 1) return sorted[middle];
  return (sorted[middle - 1] + sorted[middle]) / 2;
}

/**
 * Percentil pelo método do posto mais próximo (`rank` de 1 a 100).
 */
export function percentile(values, rank) {
  if (values.length === 0) return null;
  const sorted = values.toSorted((a, b) => a - b);
  const index = Math.ceil((rank / 100) * sorted.length) - 1;
  return sorted[Math.max(0, index)];
}

export function summarize(values) {
  return {
    count: values.length,
    median: median(values),
    p90: percentile(values, 90),
    average: average(values),
  };
}
