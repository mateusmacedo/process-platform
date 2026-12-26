import { describe, expect, it } from 'vitest';

import {
  durationText,
  isMoment,
  momentForInput,
  momentText,
  readDurationFields,
  writeDuration,
} from './iso-time';
import { untilForInput } from './timer-until';

describe('durationText', () => {
  it.each([
    ['PT30M', '30 minutos'],
    ['PT1H', '1 hora'],
    ['P2W', '2 semanas'],
    ['P1M', '1 mês'],
    ['P1DT2H', '1 dia e 2 horas'],
    [
      'P1Y2M3DT4H5M6S',
      '1 ano, 2 meses, 3 dias, 4 horas, 5 minutos e 6 segundos',
    ],
    [' P3D ', '3 dias'],
  ])('lê %s como "%s"', (text, expected) => {
    expect(durationText(text)).toBe(expected);
  });

  it.each([
    '',
    'P',
    'PT',
    'P1',
    'P1DT',
    'P1D2M',
    'P1H',
    'PT1D',
    'P1D1D',
    'PT1HT1M',
    'P1234567D',
    '2 dias',
    'etapas.pedido.prazo',
  ])('recusa "%s"', (text) => {
    expect(durationText(text)).toBeNull();
  });
});

describe('readDurationFields', () => {
  it.each([
    ['PT30M', { amount: 30, unit: 'minutes' }],
    ['PT2H', { amount: 2, unit: 'hours' }],
    ['P3D', { amount: 3, unit: 'days' }],
    ['P2W', { amount: 2, unit: 'weeks' }],
  ] as const)('lê %s e grava o mesmo texto', (text, duration) => {
    expect(readDurationFields(text)).toEqual(duration);
    expect(writeDuration(duration)).toBe(text);
  });

  it.each(['P1M', 'P1DT2H', 'P1000D', 'P0D', 'etapas.pedido.prazo'])(
    'não aproxima "%s"',
    (text) => {
      expect(readDurationFields(text)).toBeNull();
    },
  );
});

describe('momentForInput', () => {
  it('lê em UTC a data sem o fuso, como o serviço', () => {
    expect(momentForInput('2026-12-25T10:00')).toBe(
      untilForInput('2026-12-25T10:00Z'),
    );
  });

  it('mantém o instante da data com o fuso e com os segundos', () => {
    expect(momentForInput('2026-12-25T10:00:30-03:00')).toBe(
      untilForInput('2026-12-25T13:00Z'),
    );
  });

  it('fica vazio com o que não é uma data', () => {
    expect(momentForInput('etapas.pedido.data')).toBe('');
  });
});

describe('isMoment', () => {
  it.each(['2026-12-25', '2026-02-31T10:00', '2026-12-25T25:00', 'amanhã'])(
    'recusa "%s"',
    (text) => {
      expect(isMoment(text)).toBe(false);
      expect(momentText(text)).toBeNull();
    },
  );
});

describe('momentText', () => {
  it('mostra o dia e o horário do navegador', () => {
    const [date = '', time = ''] =
      untilForInput('2026-12-25T10:00Z').split('T');
    const [year, month, day] = date.split('-');
    expect(momentText('2026-12-25T10:00')).toBe(
      `${day}/${month}/${year} às ${time}`,
    );
  });
});
