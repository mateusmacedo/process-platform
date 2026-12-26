import { START_EFFECT_READERS } from './process-simulation-start-readers';

const read = (value: Record<string, unknown>) =>
  START_EFFECT_READERS[String(value.type)]?.(value);

describe('Início na trilha da simulação', () => {
  it('lê por qual Início começou e o evento que o disparou', () => {
    expect(
      read({
        type: 'process-started',
        step: 's',
        name: 'Pedido chegou',
        trigger: 'message',
        eventName: 'pedido.recebido',
      }),
    ).toEqual({
      type: 'process-started',
      at: {
        step: 's',
        name: 'Pedido chegou',
        event: { kind: 'message', eventName: 'pedido.recebido' },
      },
    });
    expect(
      read({ type: 'process-started', step: 's', name: 'R', trigger: 'timer' }),
    ).toEqual({
      type: 'process-started',
      at: { step: 's', name: 'R', event: { kind: 'timer' } },
    });
  });

  it('aceita o efeito sem o Início e com um gatilho que o painel não conhece', () => {
    expect(read({ type: 'process-started' })).toEqual({
      type: 'process-started',
    });
    expect(
      read({ type: 'process-started', step: 's', trigger: 'conditional' }),
    ).toEqual({ type: 'process-started', at: { step: 's', name: 's' } });
  });
});

describe('corrida da Decisão por evento na trilha', () => {
  it('lê quem ocorreu primeiro e quem saiu da espera', () => {
    expect(
      read({
        type: 'event-race-decided',
        step: 'g',
        name: 'O que chega primeiro?',
        winner: 'r',
        winnerName: 'Resposta',
        token: 't',
        lost: [{ step: 'p', token: 't-2', name: 'Prazo' }, 'texto'],
      }),
    ).toEqual({
      type: 'event-race-decided',
      step: 'g',
      name: 'O que chega primeiro?',
      winner: 'r',
      winnerName: 'Resposta',
      lost: [{ step: 'p', name: 'Prazo' }],
    });
  });

  it('usa o endereço quando falta o nome e recusa o que não diz quem ocorreu', () => {
    expect(
      read({ type: 'event-race-decided', step: 'g', winner: 'r' }),
    ).toMatchObject({ name: 'g', winnerName: 'r', lost: [] });
    expect(read({ type: 'event-race-decided', step: 'g' })).toBeNull();
    expect(read({ type: 'event-race-decided', winner: 'r' })).toBeNull();
  });
});
