import type { Graph } from './blocks';
import { canFollow, fitsPlace } from './event-gateway';
import { block } from './test-graph';

const graph: Graph = {
  nodes: [
    block({ id: 'decisao', type: 'event-gateway' }),
    block({ id: 'espera', type: 'wait-event' }),
    block({ id: 'etapa', type: 'task' }),
  ],
  edges: [],
};

describe('canFollow', () => {
  it.each(['wait-event', 'timer', 'receive-task'] as const)(
    'a Decisão por evento leva a %s',
    (target) => {
      expect(canFollow({ source: 'event-gateway', target })).toBe(true);
    },
  );

  it.each(['task', 'end', 'event-gateway', 'merge'] as const)(
    'a Decisão por evento não leva a %s',
    (target) => {
      expect(canFollow({ source: 'event-gateway', target })).toBe(false);
    },
  );

  it('os outros blocos não escolhem o destino', () => {
    expect(canFollow({ source: 'start', target: 'task' })).toBe(true);
  });
});

describe('fitsPlace', () => {
  it('confere os dois vizinhos do bloco novo', () => {
    const between = { sourceId: 'decisao', targetId: 'etapa' };

    expect(fitsPlace({ ...between, graph, kind: 'timer' })).toBe(true);
    expect(fitsPlace({ ...between, graph, kind: 'task' })).toBe(false);
    expect(fitsPlace({ graph, kind: 'event-gateway', targetId: 'etapa' })).toBe(
      false,
    );
    expect(
      fitsPlace({ graph, kind: 'event-gateway', targetId: 'espera' }),
    ).toBe(true);
  });

  it('sem vizinho conhecido, todo tipo cabe', () => {
    expect(fitsPlace({ graph, kind: 'task' })).toBe(true);
    expect(fitsPlace({ graph, kind: 'task', sourceId: 'sumiu' })).toBe(true);
  });
});
