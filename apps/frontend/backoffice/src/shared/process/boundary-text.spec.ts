import {
  cancelledItemsText,
  occurrenceText,
  reachText,
  remainingText,
  triggerCause,
} from './boundary-text';

describe('textos do evento de borda', () => {
  it('diz se o disparo interrompe a atividade', () => {
    expect(reachText(true)).toBe('interrompe a atividade');
    expect(reachText(false)).toBe('a atividade continua');
  });

  it.each([
    [0, null],
    [1, '1 item do "para cada" foi cancelado.'],
    [3, '3 itens do "para cada" foram cancelados.'],
  ])('diz os itens cancelados: %s', (count, text) => {
    expect(cancelledItemsText(count)).toBe(text);
  });

  it.each([
    [{ occurrence: null }, null],
    [{ occurrence: undefined, total: 5 }, null],
    [{ occurrence: 2 }, 'ocorrência 2'],
    [{ occurrence: 2, total: null }, 'ocorrência 2'],
    [{ occurrence: 2, total: 5 }, 'ocorrência 2 de 5'],
  ])('diz a ocorrência da repetição: %o', (params, text) => {
    expect(occurrenceText(params)).toBe(text);
  });

  it.each([
    ['timer', 'pelo tempo'],
    ['message', 'por uma mensagem'],
    ['signal', 'por um sinal'],
    ['error', 'por um erro'],
    ['escalation', 'por uma escalação'],
    ['person', 'por uma pessoa'],
    ['outro', null],
  ])('diz o que dispara o evento: %s', (trigger, text) => {
    expect(triggerCause(trigger)).toBe(text);
  });

  it.each([
    [{ occurrence: null, total: 5 }, null],
    [{ occurrence: undefined, total: 5 }, null],
    [{ occurrence: 2 }, null],
    [{ occurrence: 2, total: null }, null],
    [{ occurrence: 2, total: 5 }, 'faltam 3 depois desta'],
    [{ occurrence: 4, total: 5 }, 'falta 1 depois desta'],
    [{ occurrence: 5, total: 5 }, 'é a última'],
  ])('diz quantas ocorrências faltam: %o', (params, text) => {
    expect(remainingText(params)).toBe(text);
  });
});
