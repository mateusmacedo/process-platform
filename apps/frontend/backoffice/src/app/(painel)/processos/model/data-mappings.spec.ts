import type { Graph } from './blocks';
import { addMapping, removeMapping, updateMapping } from './data-mappings';
import { block, sequentialIds } from './test-graph';

const graph: Graph = {
  nodes: [
    block({
      id: 'sub',
      type: 'subprocess',
      data: {
        dataInputs: [{ id: 'i1', key: 'minimo', expression: 'etapas.a.b' }],
      },
    }),
  ],
  edges: [],
};

function inputsOf(result: Graph) {
  return result.nodes[0]?.data.dataInputs;
}

describe('addMapping', () => {
  it('acrescenta no fim da lista um dado sem chave nem expressão', () => {
    const result = addMapping({
      graph,
      nodeId: 'sub',
      list: 'dataInputs',
      createId: sequentialIds('dado'),
    });

    expect(inputsOf(result)).toEqual([
      { id: 'i1', key: 'minimo', expression: 'etapas.a.b' },
      { id: 'dado-1', key: '', expression: '' },
    ]);
  });

  it('acrescenta o dado com a chave que a versão chamada lê', () => {
    const result = addMapping({
      graph,
      nodeId: 'sub',
      list: 'dataInputs',
      createId: sequentialIds('dado'),
      key: 'valor',
    });

    expect(inputsOf(result)?.at(-1)).toEqual({
      id: 'dado-1',
      key: 'valor',
      expression: '',
    });
  });

  it('cria a lista de saídas quando o bloco ainda não tem nenhuma', () => {
    const result = addMapping({
      graph,
      nodeId: 'sub',
      list: 'dataOutputs',
      createId: sequentialIds('dado'),
    });

    expect(result.nodes[0]?.data.dataOutputs).toEqual([
      { id: 'dado-1', key: '', expression: '' },
    ]);
    expect(inputsOf(result)).toBe(inputsOf(graph));
  });

  it('devolve o mesmo grafo quando o bloco não existe', () => {
    const result = addMapping({
      graph,
      nodeId: 'outro',
      list: 'dataInputs',
      createId: sequentialIds(),
    });

    expect(result).toBe(graph);
  });
});

describe('updateMapping', () => {
  it('muda só o que veio na alteração', () => {
    const result = updateMapping({
      graph,
      nodeId: 'sub',
      list: 'dataInputs',
      mappingId: 'i1',
      patch: { key: 'limite' },
    });

    expect(inputsOf(result)).toEqual([
      { id: 'i1', key: 'limite', expression: 'etapas.a.b' },
    ]);
  });

  it('devolve o mesmo grafo quando o dado não existe', () => {
    const result = updateMapping({
      graph,
      nodeId: 'sub',
      list: 'dataInputs',
      mappingId: 'outro',
      patch: { key: 'limite' },
    });

    expect(result).toBe(graph);
  });
});

describe('removeMapping', () => {
  it('tira o dado e, com a lista vazia, deixa o bloco sem lista', () => {
    const result = removeMapping({
      graph,
      nodeId: 'sub',
      list: 'dataInputs',
      mappingId: 'i1',
    });

    expect(inputsOf(result)).toBeUndefined();
  });

  it('devolve o mesmo grafo quando o dado não existe', () => {
    const result = removeMapping({
      graph,
      nodeId: 'sub',
      list: 'dataInputs',
      mappingId: 'outro',
    });

    expect(result).toBe(graph);
  });
});
