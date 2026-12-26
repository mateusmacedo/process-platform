import { fakeRun } from './run-api-fake';
import { toRun } from './run-contract-readers';
import { toRunStart } from './run-start-contract';

const BY_MESSAGE = {
  step: 'pedido',
  stepName: 'Pedido chegou',
  kind: 'message',
  eventName: 'pedido.recebido',
};

const READ = {
  step: 'pedido',
  name: 'Pedido chegou',
  kind: 'message',
  eventName: 'pedido.recebido',
};

describe('Início da execução', () => {
  it('lê o Início e o evento, e nunca a carga dele', () => {
    expect(toRunStart({ ...BY_MESSAGE, values: { cpf: '123' } })).toEqual(READ);
  });

  it('lê o Início sem gatilho e o do tempo, que não tem nome de evento', () => {
    expect(
      toRunStart({
        step: 'loja',
        stepName: 'Loja',
        kind: 'none',
        eventName: null,
      }),
    ).toEqual({ step: 'loja', name: 'Loja' });
    expect(toRunStart({ step: 'mes', kind: 'timer' })).toEqual({
      step: 'mes',
      name: 'mes',
      kind: 'timer',
    });
  });

  it.each([undefined, null, 'pedido', {}, { step: '' }])(
    'não há Início em %j',
    (value) => {
      expect(toRunStart(value)).toBeUndefined();
    },
  );

  it('abre a execução que um evento começou, com o Início dela', () => {
    const { signalSubscriptions, messageSubscriptions, ...run } = fakeRun();
    const body = {
      ...run,
      trigger: 'event',
      start: BY_MESSAGE,
      data: null,
      stepStates: null,
    };

    expect(toRun(body)).toMatchObject({
      trigger: 'event',
      start: READ,
      signalSubscriptions,
      messageSubscriptions,
    });
    expect(toRun({ ...body, start: null })).not.toHaveProperty('start');
  });
});
