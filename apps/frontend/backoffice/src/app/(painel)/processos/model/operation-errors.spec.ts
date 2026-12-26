import type { BlockData, GraphNode } from './blocks';
import { SERVICE_DECLARATIONS } from './declarations-test-kit';
import { operationErrorRefs } from './operation-errors';
import { block } from './test-graph';

const BOUNDARY: GraphNode = {
  ...block({ id: 'borda', type: 'exception', data: { label: 'Falhou' } }),
  parentId: 'cobrar',
};

const refsWith = (data: Partial<BlockData>, node: GraphNode = BOUNDARY) => {
  const service = block({
    id: 'cobrar',
    type: 'automated-task',
    data: { label: 'Reservar', ...data },
  });
  return [
    ...operationErrorRefs({
      node,
      graph: { nodes: [service, node], edges: [] },
      declarations: SERVICE_DECLARATIONS,
    }),
  ];
};

describe('operationErrorRefs', () => {
  it('dá os erros da operação da atividade em que a borda está', () => {
    expect(refsWith({ operationRef: 'o-reservar' })).toEqual(['e-estoque']);
  });

  it.each<[string, Partial<BlockData>]>([
    ['sem erros', { operationRef: 'o-avisar' }],
    ['que não existe', { operationRef: 'o-falta' }],
    ['embutida da atividade', { activityType: 'http.request.v1' }],
    ['nenhuma', {}],
  ])('não dá nenhum com a operação %s', (_what, data) => {
    expect(refsWith(data)).toEqual([]);
  });

  it('não dá nenhum fora de uma borda presa a uma atividade', () => {
    const data = { operationRef: 'o-reservar' };

    expect(refsWith(data, { ...BOUNDARY, type: 'wait-event' })).toEqual([]);
    expect(refsWith(data, { ...BOUNDARY, parentId: undefined })).toEqual([]);
  });
});
