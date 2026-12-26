import type { Graph } from './blocks';
import {
  dataLinkProblem,
  dataUseOf,
  dataUsesOf,
  flowEdges,
  settledLink,
} from './data-links';
import {
  DOCUMENTED_PURCHASE,
  PLAIN_PURCHASE,
  PURCHASE_DATA,
} from './data-object-test-kit';
import { block, link } from './test-graph';

const order = block({ id: 'order', type: 'data-object' });
const task = block({ id: 'task', type: 'task' });

describe('dataUsesOf', () => {
  it.each([
    'task',
    'human-task',
    'approval',
    'automated-task',
    'send-message',
    'for-each',
    'subprocess',
  ])('deixa a atividade %s ler e gravar', (type) => {
    expect(dataUsesOf({ type })).toEqual(['read', 'write']);
  });

  it.each(['start', 'wait-event', 'timer', 'exception'])(
    'deixa o evento que captura (%s) só gravar',
    (type) => {
      expect(dataUsesOf({ type })).toEqual(['write']);
    },
  );

  it.each(['throw-event', 'end'])(
    'deixa o evento que lança (%s) só ler',
    (type) => {
      expect(dataUsesOf({ type })).toEqual(['read']);
    },
  );

  it.each([
    'decision',
    'merge',
    'inclusive-split',
    'parallel-join',
    'loop',
    'annotation',
    'data-object',
  ])('não dá uso de dados a %s', (type) => {
    expect(dataUsesOf({ type })).toEqual([]);
  });
});

describe('dataUseOf', () => {
  it('é leitura quando sai do objeto e gravação quando chega nele', () => {
    expect(dataUseOf({ source: order, target: task })).toBe('read');
    expect(dataUseOf({ source: task, target: order })).toBe('write');
  });

  it('não vê dado na ligação do fluxo nem na de um bloco que sumiu', () => {
    expect(dataUseOf({ source: task, target: task })).toBeUndefined();
    expect(dataUseOf({ source: undefined, target: undefined })).toBeUndefined();
    expect(dataUseOf({ source: task, target: undefined })).toBeUndefined();
  });
});

describe('flowEdges', () => {
  it('tira só as ligações de dados', () => {
    expect(flowEdges(DOCUMENTED_PURCHASE)).toEqual(PLAIN_PURCHASE.edges);
    expect(flowEdges(PURCHASE_DATA)).toEqual([]);
  });

  it('devolve a própria lista quando não há objeto de dados', () => {
    expect(flowEdges(PLAIN_PURCHASE)).toBe(PLAIN_PURCHASE.edges);
  });
});

describe('dataLinkProblem', () => {
  it('recusa a ponta que não é atividade nem evento', () => {
    const target = block({ id: 'merge', type: 'merge' });

    expect(
      dataLinkProblem({ source: order, target, use: 'read', others: [] }),
    ).toBe('data-end');
  });

  it('recusa ler no evento que só grava e gravar no evento que só lê', () => {
    const start = block({ id: 'start', type: 'start' });
    const end = block({ id: 'end', type: 'end' });

    expect(
      dataLinkProblem({
        source: order,
        target: start,
        use: 'read',
        others: [],
      }),
    ).toBe('data-write-only');
    expect(
      dataLinkProblem({ source: end, target: order, use: 'write', others: [] }),
    ).toBe('data-read-only');
  });

  it('recusa a mesma dupla no mesmo sentido, e aceita a volta', () => {
    const read = link({ source: 'order', target: 'task' });

    expect(
      dataLinkProblem({
        source: order,
        target: task,
        use: 'read',
        others: [read],
      }),
    ).toBe('duplicate');
    expect(
      dataLinkProblem({
        source: task,
        target: order,
        use: 'write',
        others: [read],
      }),
    ).toBeNull();
  });
});

describe('settledLink', () => {
  const graph: Graph = {
    nodes: [
      order,
      task,
      block({
        id: 'approve',
        type: 'approval',
        data: { dueIn: { amount: 1, unit: 'days' } },
      }),
    ],
    edges: [],
  };

  it('grava pela primeira saída da etapa, qualquer que seja a do arraste', () => {
    for (const sourceHandle of ['approved', 'rejected', 'expired']) {
      expect(
        settledLink({
          graph,
          link: { source: 'approve', target: 'order', sourceHandle },
        }),
      ).toEqual({
        source: 'approve',
        target: 'order',
        sourceHandle: 'approved',
        targetHandle: 'in',
      });
    }
  });

  it('lê pela saída do objeto', () => {
    expect(
      settledLink({ graph, link: { source: 'order', target: 'task' } }),
    ).toMatchObject({ sourceHandle: 'out', targetHandle: 'in' });
  });

  it('não mexe na ligação do fluxo nem na de um bloco que sumiu', () => {
    const flow = {
      source: 'approve',
      target: 'task',
      sourceHandle: 'rejected',
    };
    const orphan = { source: 'gone', target: 'order' };

    expect(settledLink({ graph, link: flow })).toBe(flow);
    expect(settledLink({ graph, link: orphan })).toBe(orphan);
  });
});
