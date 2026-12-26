import { eventStarts, plainStarts, processStarts } from './process-starts';

const DOCUMENT = {
  version: 2,
  graph: {
    nodes: [
      { id: 's-1', type: 'start', data: { label: ' Loja ' } },
      {
        id: 's-2',
        type: 'start',
        data: {
          label: 'Pedido chegou',
          eventDefinitions: [{ id: 'd-1', type: 'message', messageRef: 'm-1' }],
        },
      },
      {
        id: 's-3',
        type: 'start',
        data: {
          eventDefinitions: [{ id: 'd-2', type: 'timer', timeCycle: 'R/P1D' }],
          eventDefinitionRefs: ['r-1', 'sumiu'],
        },
      },
      {
        id: 'sub',
        type: 'subprocess',
        data: { process: { nodes: [{ id: 'dentro', type: 'start' }] } },
      },
    ],
  },
  declarations: {
    messages: [{ id: 'm-1', name: 'pedido.recebido' }],
    signals: [{ id: 'x-1', name: 'pedido-pago' }],
    eventDefinitions: [
      { id: 'r-1', type: 'signal', signalRef: 'x-1' },
      { id: 'r-2', type: 'signal', signalRef: 'x-1' },
    ],
  },
};

describe('Inícios do desenho', () => {
  it('lê os do canvas principal com o nome e os eventos de cada um', () => {
    expect(processStarts(DOCUMENT)).toEqual([
      { nodeId: 's-1', name: 'Loja', events: [] },
      {
        nodeId: 's-2',
        name: 'Pedido chegou',
        events: [
          {
            definitionId: 'd-1',
            kind: 'message',
            eventName: 'pedido.recebido',
          },
        ],
      },
      {
        nodeId: 's-3',
        name: 'Início sem título',
        events: [
          {
            definitionId: 'd-2',
            kind: 'timer',
            timer: { timeCycle: 'R/P1D' },
          },
          { definitionId: 'r-1', kind: 'signal', eventName: 'pedido-pago' },
        ],
      },
    ]);
  });

  it('separa os que uma pessoa começa dos que um evento dispara', () => {
    const starts = processStarts(DOCUMENT);

    expect(plainStarts(starts).map(({ nodeId }) => nodeId)).toEqual(['s-1']);
    expect(eventStarts(starts).map(({ nodeId }) => nodeId)).toEqual([
      's-2',
      's-3',
    ]);
  });

  it('ignora o que não reconhece, sem derrubar a leitura', () => {
    const odd = {
      graph: {
        nodes: [
          'texto',
          { type: 'start' },
          {
            id: 's',
            type: 'start',
            data: {
              label: 'S',
              eventDefinitions: [
                { id: 'a', type: 'conditional' },
                { type: 'signal' },
                { id: 'b', type: 'signal', signalRef: 'sumiu' },
              ],
            },
          },
          { id: 't', type: 'start' },
        ],
      },
    };

    expect(processStarts(odd)).toEqual([
      {
        nodeId: 's',
        name: 'S',
        events: [{ definitionId: 'b', kind: 'signal' }],
      },
      { nodeId: 't', name: 'Início sem título', events: [] },
    ]);
    expect(processStarts({})).toEqual([]);
  });
});
