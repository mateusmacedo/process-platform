import type { BlockData, Graph, GraphNode } from './blocks';
import {
  compiled,
  finance,
  paymentProcess,
  purchaseStep,
  stepOf,
} from './plan-compile-test-kit';
import { block, link } from './test-graph';

describe('compilePlan: Subprocesso', () => {
  interface ParentParams {
    readonly process?: Graph;
    readonly data?: Partial<BlockData>;
  }

  function parent({ process, data }: ParentParams): GraphNode {
    const own = { ...data, process };
    return block({ id: 'parent', type: 'subprocess', data: own });
  }

  it('compila o canvas interno como o roteiro da etapa', () => {
    const out = { id: 'out', meaning: 'next' };

    expect(purchaseStep('payment')).toEqual({
      id: 'payment',
      key: 'payment',
      kind: 'subprocess',
      label: 'payment',
      details: [{ label: 'Objetivo', value: 'Pagar o fornecedor' }],
      exits: [{ ...out, to: 'delivery' }],
      inner: {
        startId: 'pay-start',
        steps: [
          {
            id: 'pay-start',
            kind: 'start',
            label: 'pay-start',
            details: [{ label: 'Gatilho', value: 'Manual' }],
            exits: [{ ...out, to: 'pay-check' }],
          },
          {
            id: 'pay-check',
            key: 'conferir',
            kind: 'task',
            label: 'Conferir',
            exits: [{ ...out, to: 'pay-end' }],
          },
          {
            id: 'pay-end',
            kind: 'end',
            label: 'pay-end',
            exits: [],
            outcome: { kind: 'completed', label: 'Concluído' },
          },
        ],
      },
    });
  });

  it('compila subprocesso dentro de subprocesso', () => {
    const child = block({
      id: 'child',
      type: 'subprocess',
      data: { process: paymentProcess },
    });
    const middle: Graph = {
      nodes: [block({ id: 'middle-start', type: 'start' }), child],
      edges: [link({ source: 'middle-start', target: 'child' })],
    };

    const step = compiled(parent({ process: middle }));

    expect(step?.inner?.startId).toBe('middle-start');
    expect(step?.inner?.steps[1]?.inner?.startId).toBe('pay-start');
  });

  it('não liga a etapa interna a um bloco de outro nível', () => {
    const process: Graph = {
      nodes: [block({ id: 'inner-start', type: 'start' })],
      edges: [link({ source: 'inner-start', target: 'outside' })],
    };
    const nodes = [parent({ process }), block({ id: 'outside', type: 'task' })];

    const step = stepOf({ id: 'parent', nodes });

    expect(step?.inner?.steps[0]?.exits[0]?.to).toBeUndefined();
  });

  it('usa as raias do desenho para o papel das etapas internas', () => {
    const pay = block({
      id: 'pay',
      type: 'task',
      data: { laneId: finance.id },
    });
    const process: Graph = {
      nodes: [block({ id: 'inner-start', type: 'start' }), pay],
      edges: [],
    };
    const nodes = [parent({ process })];

    const step = stepOf({ id: 'parent', nodes, lanes: [finance] });

    expect(step?.inner?.steps[1]?.role).toBe('Financeiro');
  });

  it('fica sem roteiro interno quando o canvas interno não tem Início', () => {
    const process: Graph = {
      nodes: [block({ id: 'pay', type: 'task' })],
      edges: [],
    };
    const data = { inputs: 'Fatura', outputs: 'Comprovante' };

    expect(compiled(parent({ process, data }))).toEqual({
      id: 'parent',
      key: 'parent',
      kind: 'subprocess',
      label: 'parent',
      details: [
        { label: 'Entradas', value: 'Fatura' },
        { label: 'Saídas esperadas', value: 'Comprovante' },
      ],
      exits: [{ id: 'out', meaning: 'next' }],
    });
  });

  it('fica sem roteiro interno quando não tem canvas interno', () => {
    expect(compiled(parent({}))?.inner).toBeUndefined();
  });
});
