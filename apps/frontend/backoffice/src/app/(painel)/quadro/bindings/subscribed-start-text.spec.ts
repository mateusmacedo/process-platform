import type { SubscribedStart } from '@/shared/api/board-starts-contract';

import { subscribedStartLines } from './subscribed-start-text';

const ROUTINE: SubscribedStart = {
  nodeId: 'rotina',
  name: 'Todo dia',
  kind: 'timer',
  timeZone: 'America/Sao_Paulo',
};
const ORDER: SubscribedStart = {
  nodeId: 'pedido',
  name: 'Pedido chegou',
  kind: 'message',
};

describe('o que o serviço diz de cada Início inscrito', () => {
  it('diz a próxima vez no fuso do desenho', () => {
    expect(
      subscribedStartLines([{ ...ROUTINE, nextAt: '2099-01-05T11:00:00Z' }]),
    ).toEqual([
      'Todo dia: próxima vez em 05/01/2099 às 08:00 (America/Sao_Paulo).',
    ]);
  });

  it('com um fuso que o navegador não conhece, diz a hora sem o nome dele', () => {
    const [line] = subscribedStartLines([
      {
        ...ROUTINE,
        timeZone: 'Lua/Mar_da_Tranquilidade',
        nextAt: '2099-01-05T11:00:00Z',
      },
    ]);

    expect(line).toMatch(
      /^Todo dia: próxima vez em 05\/01\/2099 às \d\d:\d\d\.$/,
    );
  });

  it('sem outra vez, diz por quê', () => {
    expect(subscribedStartLines([ROUTINE])).toEqual([
      'Todo dia: não há próxima vez, porque a data passou ou a repetição acabou.',
    ]);
  });

  it('com um problema, diz que o Início não dispara', () => {
    expect(
      subscribedStartLines([
        { ...ORDER, problem: 'O Início não diz o nome do evento.' },
      ]),
    ).toEqual([
      'Pedido chegou: não dispara. O Início não diz o nome do evento.',
    ]);
  });

  it('não diz nada do sinal e da mensagem que ainda não chegaram', () => {
    expect(subscribedStartLines([ORDER])).toEqual([]);
  });

  it('diz quando foi a última vez, no tempo junto da próxima', () => {
    expect(
      subscribedStartLines([
        {
          ...ROUTINE,
          nextAt: '2099-01-05T11:00:00Z',
          lastOccurrence: { occurredAt: '2099-01-04T11:00:00Z' },
        },
      ]),
    ).toEqual([
      'Todo dia: próxima vez em 05/01/2099 às 08:00 (America/Sao_Paulo).',
      'Todo dia: última vez em 04/01/2099 às 08:00 (America/Sao_Paulo).',
    ]);
  });

  it.each([
    ['version-inactive', 'a versão do processo está desativada'],
    ['chain-too-deep', 'um processo disparou o outro além de 5 vezes seguidas'],
    ['outro-motivo', 'motivo que esta tela não conhece (outro-motivo)'],
  ])(
    'diz por que a última vez não começou o processo: %s',
    (refusal, reason) => {
      const [line] = subscribedStartLines([
        {
          ...ORDER,
          lastOccurrence: { occurredAt: '2099-01-04T11:00:00Z', refusal },
        },
      ]);

      expect(line).toMatch(/^Pedido chegou: a última vez, em 04\/01\/2099 às/);
      expect(line).toContain(`não começou o processo: ${reason}.`);
    },
  );
});
