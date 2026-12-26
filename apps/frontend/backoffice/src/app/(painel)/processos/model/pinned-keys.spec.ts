import type { BlockData, Graph } from './blocks';
import { withPinnedKeys } from './pinned-keys';
import { block } from './test-graph';

const FIELD = { id: 'f-1', label: 'Valor', type: 'number', required: true };

function graphWith(data: Partial<BlockData> = {}): Graph {
  const fields = [FIELD] as BlockData['fields'];
  return {
    nodes: [
      block({
        id: 'pedir',
        type: 'human-task',
        data: { label: 'Pedido', fields, ...data },
      }),
    ],
    edges: [],
  };
}

const PICK = {
  nodeId: 'pedir',
  stepKey: 'pedido',
  dataKey: 'valor',
  fieldId: 'f-1',
};

const keysOf = (graph: Graph) => {
  const [{ data }] = graph.nodes;
  return [data.key, data.fields?.[0].key];
};

describe('withPinnedKeys', () => {
  it('grava a chave sugerida do bloco e a do campo', () => {
    const pinned = withPinnedKeys({ graph: graphWith(), pick: PICK });

    expect(keysOf(pinned)).toEqual(['pedido', 'valor']);
  });

  it('grava só a do bloco quando o dado não vem de um campo', () => {
    const pick = { ...PICK, fieldId: undefined };

    expect(keysOf(withPinnedKeys({ graph: graphWith(), pick }))).toEqual([
      'pedido',
      undefined,
    ]);
  });

  it('não grava como chave do bloco a de uma captura dele', () => {
    const pick = { ...PICK, stepKey: 'recebido', fieldId: undefined };
    const graph = graphWith();

    expect(withPinnedKeys({ graph, pick })).toBe(graph);
  });

  it('não grava nada para o caminho por dentro de um objeto capturado', () => {
    const pick = {
      ...PICK,
      stepKey: 'recebido',
      dataKey: 'cliente.nome',
      fieldId: undefined,
    };
    const graph = graphWith();

    expect(withPinnedKeys({ graph, pick })).toBe(graph);
  });

  it('devolve o mesmo desenho com as chaves já escritas ou sem o bloco', () => {
    const fields = [{ ...FIELD, key: 'total' }] as BlockData['fields'];
    const written = graphWith({ key: 'compra', fields });

    expect(withPinnedKeys({ graph: written, pick: PICK })).toBe(written);
    expect(
      withPinnedKeys({ graph: written, pick: { ...PICK, nodeId: 'sumiu' } }),
    ).toBe(written);
  });
});
