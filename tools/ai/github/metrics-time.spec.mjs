import { describe, expect, it } from 'vitest';

import {
  average,
  earliest,
  hoursBetween,
  inWeek,
  inWindow,
  isoDay,
  lastWeeks,
  median,
  minutesBetween,
  percentile,
  round,
  summarize,
  weekLabel,
  weekStart,
} from './metrics-time.mjs';

const TUESDAY = new Date('2026-12-08T12:00:00Z');

describe('weekStart', () => {
  it('volta para a segunda-feira, em UTC', () => {
    expect(weekStart(TUESDAY).toISOString()).toBe('2026-12-07T00:00:00.000Z');
  });

  it('mantém a segunda-feira e leva o domingo à segunda anterior', () => {
    expect(weekStart('2026-12-07T23:59:59Z').toISOString()).toBe(
      '2026-12-07T00:00:00.000Z',
    );
    expect(weekStart('2026-12-13T10:00:00Z').toISOString()).toBe(
      '2026-12-07T00:00:00.000Z',
    );
  });
});

describe('lastWeeks', () => {
  it('lista da semana mais antiga à atual, cada uma de 7 dias', () => {
    const weeks = lastWeeks(TUESDAY, 3);

    expect(weeks.map(weekLabel)).toEqual(['23/11', '30/11', '07/12']);
    expect(isoDay(weeks[0].end)).toBe('2026-11-30');
    expect(isoDay(weeks.at(-1).end)).toBe('2026-12-14');
  });
});

describe('inWeek e inWindow', () => {
  const weeks = lastWeeks(TUESDAY, 2);

  it('inclui o início da semana e exclui o fim', () => {
    expect(inWeek(weeks[0], '2026-12-07T00:00:00Z')).toBe(false);
    expect(inWeek(weeks[1], '2026-12-07T00:00:00Z')).toBe(true);
    expect(inWeek(weeks[0], '2026-11-30T00:00:00Z')).toBe(true);
    expect(inWeek(weeks[0], '2026-12-06T23:59:59Z')).toBe(true);
  });

  it('trata data ausente como fora', () => {
    expect(inWeek(weeks[0], null)).toBe(false);
    expect(inWindow(weeks, undefined)).toBe(false);
  });

  it('cobre da primeira à última semana', () => {
    expect(inWindow(weeks, '2026-11-30T00:00:00Z')).toBe(true);
    expect(inWindow(weeks, '2026-12-13T23:00:00Z')).toBe(true);
    expect(inWindow(weeks, '2026-12-14T00:00:00Z')).toBe(false);
    expect(inWindow(weeks, '2026-11-29T23:00:00Z')).toBe(false);
  });
});

describe('intervalos', () => {
  it('calcula horas e minutos entre duas datas', () => {
    expect(hoursBetween('2026-12-01T00:00:00Z', '2026-12-01T06:30:00Z')).toBe(
      6.5,
    );
    expect(minutesBetween('2026-12-01T00:00:00Z', '2026-12-01T00:04:00Z')).toBe(
      4,
    );
  });

  it('escolhe a data mais antiga e devolve null sem datas', () => {
    expect(earliest(['2026-12-02T00:00:00Z', '2026-12-01T00:00:00Z'])).toBe(
      '2026-12-01T00:00:00Z',
    );
    expect(earliest([])).toBeNull();
  });
});

describe('estatística', () => {
  it('calcula a mediana de quantidade ímpar e par', () => {
    expect(median([5, 1, 3])).toBe(3);
    expect(median([4, 1, 3, 2])).toBe(2.5);
    expect(median([])).toBeNull();
  });

  it('calcula o percentil pelo posto mais próximo', () => {
    const values = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10];

    expect(percentile(values, 90)).toBe(9);
    expect(percentile([7], 90)).toBe(7);
    expect(percentile([], 90)).toBeNull();
  });

  it('calcula a média e resume a amostra', () => {
    expect(average([1, 2, 6])).toBe(3);
    expect(average([])).toBeNull();
    expect(summarize([2, 4])).toEqual({
      count: 2,
      median: 3,
      p90: 4,
      average: 3,
    });
  });

  it('arredonda e devolve null para valor ausente ou inválido', () => {
    expect(round(2.345)).toBe(2.3);
    expect(round(2.345, 2)).toBe(2.35);
    expect(round(null)).toBeNull();
    expect(round(undefined)).toBeNull();
    expect(round(Number.NaN)).toBeNull();
  });
});
