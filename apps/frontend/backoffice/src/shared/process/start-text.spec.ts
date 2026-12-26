import { isStartEventKind, startEventText, startedBy } from './start-text';

describe('o que começou o processo', () => {
  it.each([
    [{ kind: 'timer' }, 'Tempo', ' pelo tempo'],
    [{ kind: 'signal', eventName: 'pago' }, 'Sinal pago', ' pelo sinal pago'],
    [
      { kind: 'message', eventName: 'pedido' },
      'Mensagem pedido',
      ' pela mensagem pedido',
    ],
  ] as const)('diz o evento %o', (event, noun, cause) => {
    expect(startEventText(event)).toBe(noun);
    expect(startedBy({ event })).toBe(cause);
  });

  it('diz o Início por onde começou, com e sem evento', () => {
    expect(startedBy({})).toBe('');
    expect(startedBy({ startName: 'Loja' })).toBe(' no Início "Loja"');
    expect(startedBy({ startName: 'Rotina', event: { kind: 'timer' } })).toBe(
      ' pelo tempo, no Início "Rotina"',
    );
  });

  it('só reconhece os gatilhos do Início', () => {
    expect(isStartEventKind('timer')).toBe(true);
    expect(isStartEventKind('error')).toBe(false);
    expect(isStartEventKind('toString')).toBe(false);
    expect(isStartEventKind(undefined)).toBe(false);
  });
});
