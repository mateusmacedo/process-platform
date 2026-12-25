import {
  parseRetention,
  retentionText,
  writeRetention,
} from './message-retention';

describe('prazo de retenção da mensagem', () => {
  it.each([
    ['PT24H', { amount: 24, unit: 'hours' }],
    ['P2D', { amount: 2, unit: 'days' }],
    ['PT1M', { amount: 1, unit: 'minutes' }],
    [' pt30m ', { amount: 30, unit: 'minutes' }],
    ['P1DT12H', { amount: 2160, unit: 'minutes' }],
    ['PT1H30M', { amount: 90, unit: 'minutes' }],
    ['P30D', { amount: 30, unit: 'days' }],
  ])('lê %s', (text, time) => {
    expect(parseRetention(text)).toEqual(time);
  });

  it.each(['', 'P', 'PT', 'PT0M', 'P31D', 'PT721H', 'PT90S', 'P1W', '24h'])(
    'não lê "%s", que o serviço recusa ou a tela não sabe dizer',
    (text) => {
      expect(parseRetention(text)).toBeNull();
      expect(retentionText(text)).toBe('');
    },
  );

  it.each([
    [{ amount: 5, unit: 'minutes' }, 'PT5M', '5 minutos'],
    [{ amount: 1, unit: 'hours' }, 'PT1H', '1 hora'],
    [{ amount: 1, unit: 'days' }, 'P1D', '1 dia'],
    [{ amount: 7, unit: 'days' }, 'P7D', '7 dias'],
  ] as const)('grava %o como %s e diz "%s"', (time, written, text) => {
    expect(writeRetention(time)).toBe(written);
    expect(retentionText(written)).toBe(text);
  });
});
