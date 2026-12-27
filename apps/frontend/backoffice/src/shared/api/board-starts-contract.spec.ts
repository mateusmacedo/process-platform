import { toBoardStarts } from './board-starts-contract';

const TIMER = {
  nodeId: 'rotina',
  name: 'Todo dia',
  kind: 'timer',
  eventName: null,
  timeDate: null,
  timeCycle: 'R/2099-01-05T08:00/P1D',
  timeZone: 'America/Sao_Paulo',
  nextAt: '2099-01-05T11:00:00Z',
  problem: null,
  lastOccurrence: { occurredAt: '2099-01-04T11:00:00Z', runId: 'run-1' },
};

function boardWith(start: object) {
  return {
    items: [{ bindingKey: 'compras', bindingVersion: 2, starts: [start] }],
  };
}

describe('Inícios inscritos do quadro', () => {
  it('lê o próximo disparo, o fuso e a última ocorrência de cada Início', () => {
    expect(toBoardStarts(boardWith(TIMER))).toEqual([
      {
        bindingKey: 'compras',
        bindingVersion: 2,
        starts: [
          {
            nodeId: 'rotina',
            name: 'Todo dia',
            kind: 'timer',
            timeZone: 'America/Sao_Paulo',
            nextAt: '2099-01-05T11:00:00Z',
            lastOccurrence: { occurredAt: '2099-01-04T11:00:00Z' },
          },
        ],
      },
    ]);
  });

  it('lê o problema, o motivo da recusa e, sem nome, o endereço do Início', () => {
    const start = {
      nodeId: 'pedido',
      name: '',
      kind: 'message',
      nextAt: null,
      problem: 'O Início não diz o nome do evento.',
      lastOccurrence: {
        occurredAt: '2099-01-04T11:00:00Z',
        runId: null,
        refusal: 'chain-too-deep',
      },
    };

    expect(toBoardStarts(boardWith(start))?.[0].starts).toEqual([
      {
        nodeId: 'pedido',
        name: 'pedido',
        kind: 'message',
        problem: 'O Início não diz o nome do evento.',
        lastOccurrence: {
          occurredAt: '2099-01-04T11:00:00Z',
          refusal: 'chain-too-deep',
        },
      },
    ]);
  });

  it.each([
    ['sem a lista', {}],
    ['com um vínculo sem a versão', { items: [{ bindingKey: 'compras' }] }],
    ['com um vínculo que não é objeto', { items: ['compras'] }],
    ['com um Início de tipo desconhecido', boardWith({ ...TIMER, kind: 'x' })],
    ['com um Início sem o endereço', boardWith({ ...TIMER, nodeId: '' })],
  ])('recusa a resposta %s', (_case, value) => {
    expect(toBoardStarts(value)).toBeNull();
  });
});
