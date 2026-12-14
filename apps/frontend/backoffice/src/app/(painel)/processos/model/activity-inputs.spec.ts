import {
  activityChange,
  inputExpression,
  setActivityInput,
} from './activity-inputs';
import type { BlockData, Graph } from './blocks';
import { block, sequentialIds } from './test-graph';

const graph: Graph = {
  nodes: [
    block({
      id: 'call',
      type: 'automated-task',
      data: {
        activityType: 'http.request.v1',
        inputMappings: [{ id: 'i1', key: 'method', expression: '"POST"' }],
      },
    }),
  ],
  edges: [],
};

function inputsOf(result: Graph) {
  return result.nodes[0]?.data.inputMappings;
}

describe('setActivityInput', () => {
  it('cria a entrada do campo que ainda não tinha expressão', () => {
    const result = setActivityInput({
      graph,
      nodeId: 'call',
      key: 'path',
      expression: '"/pedidos"',
      createId: sequentialIds('entrada'),
    });

    expect(inputsOf(result)).toEqual([
      { id: 'i1', key: 'method', expression: '"POST"' },
      { id: 'entrada-1', key: 'path', expression: '"/pedidos"' },
    ]);
  });

  it('troca a expressão do campo que já tinha uma, mantendo o id', () => {
    const result = setActivityInput({
      graph,
      nodeId: 'call',
      key: 'method',
      expression: '"GET"',
      createId: sequentialIds('entrada'),
    });

    expect(inputsOf(result)).toEqual([
      { id: 'i1', key: 'method', expression: '"GET"' },
    ]);
  });

  it('tira o campo com a expressão em branco, e a lista vazia fica sem valor', () => {
    const result = setActivityInput({
      graph,
      nodeId: 'call',
      key: 'method',
      expression: '  ',
      createId: sequentialIds('entrada'),
    });

    expect(inputsOf(result)).toBeUndefined();
  });

  it('devolve o mesmo grafo quando nada muda', () => {
    const same = setActivityInput({
      graph,
      nodeId: 'call',
      key: 'method',
      expression: '"POST"',
      createId: sequentialIds('entrada'),
    });
    const blankUnknown = setActivityInput({
      graph,
      nodeId: 'call',
      key: 'body',
      expression: '',
      createId: sequentialIds('entrada'),
    });
    const missingBlock = setActivityInput({
      graph,
      nodeId: 'nenhum',
      key: 'path',
      expression: '"/x"',
      createId: sequentialIds('entrada'),
    });

    expect(same).toBe(graph);
    expect(blankUnknown).toBe(graph);
    expect(missingBlock).toBe(graph);
  });
});

describe('inputExpression', () => {
  it('lê a expressão do campo, ou vazio quando ele não tem', () => {
    const data = graph.nodes[0]?.data ?? { label: '' };

    expect(inputExpression({ data, key: 'method' })).toBe('"POST"');
    expect(inputExpression({ data, key: 'path' })).toBe('');
  });
});

describe('activityChange', () => {
  const data: BlockData = {
    label: 'Registrar',
    activityType: 'http.request.v1',
    connectionId: 'c-erp',
    inputMappings: [
      { id: 'i1', key: 'method', expression: '"POST"' },
      { id: 'i2', key: 'body', expression: '"{}"' },
    ],
  };

  it('mantém a conexão que serve e só as expressões dos campos que a atividade nova tem', () => {
    const patch = activityChange({
      data,
      activityType: 'http.request.v2',
      keepConnection: true,
      inputKeys: new Set(['method', 'path']),
    });

    expect(patch).toEqual({
      activityType: 'http.request.v2',
      connectionId: 'c-erp',
      inputMappings: [{ id: 'i1', key: 'method', expression: '"POST"' }],
    });
  });

  it('tira a conexão que não serve e a lista que fica vazia', () => {
    const patch = activityChange({
      data,
      activityType: 'email.send.v1',
      keepConnection: false,
      inputKeys: new Set(['to', 'subject']),
    });

    expect(patch).toEqual({
      activityType: 'email.send.v1',
      connectionId: undefined,
      inputMappings: undefined,
    });
  });
});
