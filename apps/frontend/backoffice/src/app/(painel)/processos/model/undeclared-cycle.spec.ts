import type { Graph } from './blocks';
import { block, link } from './test-graph';
import { closesCycleWithoutLoop, returnsWithoutLoop } from './undeclared-cycle';

/** Início > Voltar > Corrigir > Conferir, com a volta de Conferir para Voltar por `through`. */
function rework(through: 'merge' | 'loop'): Graph {
  return {
    nodes: [
      block({ id: 'start', type: 'start' }),
      block({ id: 'back', type: 'merge' }),
      block({ id: 'fix', type: 'human-task' }),
      block({ id: 'again', type: through }),
      block({ id: 'end', type: 'end' }),
    ],
    edges: [
      link({ source: 'start', target: 'back' }),
      link({ source: 'back', target: 'fix' }),
      link({ source: 'fix', target: 'again' }),
      link({ source: 'again', target: 'back' }),
    ],
  };
}

describe('ciclo sem Laço', () => {
  it('reconhece a Convergência a que o caminho volta e a conexão que fecha a volta', () => {
    const graph = rework('merge');

    expect(returnsWithoutLoop({ graph, mergeId: 'back' })).toBe(true);
    expect(
      closesCycleWithoutLoop({ graph, source: 'again', target: 'back' }),
    ).toBe(true);
  });

  it('não conta a volta que passa por um Laço', () => {
    const graph = rework('loop');

    expect(returnsWithoutLoop({ graph, mergeId: 'back' })).toBe(false);
    expect(
      closesCycleWithoutLoop({ graph, source: 'again', target: 'back' }),
    ).toBe(false);
  });

  it('não toma por volta a conexão que chega à Convergência pela primeira vez nem a que chega a outro bloco', () => {
    const graph = rework('merge');

    expect(
      closesCycleWithoutLoop({ graph, source: 'start', target: 'back' }),
    ).toBe(false);
    expect(
      closesCycleWithoutLoop({ graph, source: 'back', target: 'fix' }),
    ).toBe(false);
  });
});
