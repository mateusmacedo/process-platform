import type { GraphNode, InnerProcess } from './blocks';
import { DOCUMENT_VERSION } from './document';
import { serializeDocument } from './draft';
import { withInnerGraph } from './subprocess';
import { callPatch } from './subprocess-call';
import { block, link } from './test-graph';

function nested(depth: number): InnerProcess {
  const leaf = block({ id: 'leaf', type: 'task' });
  if (depth === 0) {
    return { nodes: [leaf], edges: [] };
  }
  const sub: GraphNode = {
    ...block({ id: `sub-${depth}`, type: 'subprocess' }),
    data: { label: 'Sub', process: nested(depth - 1) },
  };
  return { nodes: [sub], edges: [] };
}

function textOf(graph: InnerProcess): string {
  return serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [{ id: 'lane-1', name: 'Financeiro', width: 256 }],
    graph: { nodes: [...graph.nodes], edges: [...graph.edges] },
  });
}

const payment: InnerProcess = {
  nodes: [
    block({ id: 'start', type: 'start' }),
    block({ id: 'pay', type: 'task', data: { label: 'Pagar' } }),
  ],
  edges: [link({ source: 'start', target: 'pay' })],
};

const called = { definitionId: 'process-2', name: 'Pagamento', version: 1 };

describe('callPatch', () => {
  it('traz a referência e a cópia do desenho principal da versão, sem as raias', () => {
    const result = callPatch({ called, documentText: textOf(payment) });

    expect(result).toEqual({
      ok: true,
      patch: {
        called,
        process: { nodes: expect.any(Array), edges: expect.any(Array) },
      },
    });
    expect(
      result.ok && result.patch.process.nodes.map((node) => node.id),
    ).toEqual(['start', 'pay']);
  });

  it('recusa a versão ilegível', () => {
    expect(callPatch({ called, documentText: '{quebrado' })).toEqual({
      ok: false,
      message: 'Não foi possível ler essa versão do processo.',
    });
  });

  it('aceita a versão com tantos níveis de subprocesso quanto ela tiver: o limite é da validação do serviço', () => {
    const result = callPatch({ called, documentText: textOf(nested(6)) });

    expect(result.ok).toBe(true);
  });
});

describe('withInnerGraph numa chamada', () => {
  it('desliga a chamada quando o desenho de dentro muda', () => {
    const caller: GraphNode = {
      ...block({ id: 'billing', type: 'subprocess' }),
      data: {
        label: 'Cobrança',
        process: payment,
        called: { definitionId: 'process-2', name: 'Pagamento', version: 1 },
      },
    };
    const root = { nodes: [caller], edges: [] };
    const edited = { ...payment, nodes: payment.nodes.slice(0, 1) };

    const next = withInnerGraph({ root, path: ['billing'], inner: edited });

    expect(next.nodes[0]?.data.called).toBeUndefined();
    expect(next.nodes[0]?.data.process).toBe(edited);
  });

  it('desliga também a propagação do cancelamento, que só vale com a chamada', () => {
    const caller: GraphNode = {
      ...block({ id: 'billing', type: 'subprocess' }),
      data: {
        label: 'Cobrança',
        process: payment,
        called,
        cancelPropagation: 'let-finish',
      },
    };
    const root = { nodes: [caller], edges: [] };
    const edited = { ...payment, nodes: payment.nodes.slice(0, 1) };

    const next = withInnerGraph({ root, path: ['billing'], inner: edited });

    expect(next.nodes[0]?.data.cancelPropagation).toBeUndefined();
  });
});
