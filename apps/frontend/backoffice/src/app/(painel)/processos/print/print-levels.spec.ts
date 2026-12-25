import { exitKey, type StepState } from '@/shared/process/step-marks';
import type { InnerProcess } from '../model/blocks';
import { DOCUMENT_VERSION, type ProcessDocument } from '../model/document';
import { block, link } from '../model/test-graph';
import { printLevels } from './print-levels';

const refund: InnerProcess = {
  nodes: [block({ id: 'pay-back', type: 'task', data: { label: 'Devolver' } })],
  edges: [],
};

const billing: InnerProcess = {
  nodes: [
    block({ id: 'charge', type: 'task', data: { label: 'Cobrar' } }),
    block({
      id: 'refund',
      type: 'subprocess',
      data: { label: 'Estorno', process: refund },
    }),
  ],
  edges: [link({ source: 'charge', target: 'refund' })],
};

const document: ProcessDocument = {
  version: DOCUMENT_VERSION,
  lanes: [{ id: 'l', name: 'Financeiro', width: 256 }],
  graph: {
    nodes: [
      block({ id: 'start', type: 'start', data: { label: 'Início' } }),
      block({
        id: 'billing',
        type: 'subprocess',
        data: { label: 'Cobrança', process: billing },
      }),
      block({
        id: 'blank',
        type: 'subprocess',
        data: { label: 'Sem desenho' },
      }),
    ],
    edges: [link({ source: 'start', target: 'billing' })],
  },
};

describe('printLevels', () => {
  it('lista o processo principal e o desenho de cada subprocesso, na ordem', () => {
    const levels = printLevels({ document });

    expect(levels.map(({ key, name }) => ({ key, name }))).toEqual([
      { key: '', name: 'Processo principal' },
      { key: 'billing', name: 'Cobrança' },
      { key: 'billing/refund', name: 'Cobrança > Estorno' },
    ]);
    expect(levels.map((level) => level.lanes.length)).toEqual([1, 0, 0]);
  });

  it('sai sem marca nenhuma quando não há execução', () => {
    const [root] = printLevels({ document });

    expect(root.marks.nodes.size).toBe(0);
    expect(root.marks.takenEdges.size).toBe(0);
  });

  it('leva a cada nível as marcas que a execução deixou nele', () => {
    const [root, inner] = printLevels({
      document,
      run: {
        states: new Map<string, StepState>([
          ['start', 'done'],
          ['billing/charge', 'active'],
        ]),
        takenExits: new Set([exitKey({ stepRef: 'start', exitId: 'out' })]),
        progress: new Map([['billing/charge', { done: 1, total: 3 }]]),
      },
    });

    expect(root.marks.nodes.get('start')).toBe('done');
    expect([...root.marks.takenEdges]).toEqual(['start-out-billing']);
    expect(inner.marks.nodes.get('charge')).toBe('active');
    expect(inner.marks.progress?.get('charge')).toEqual({ done: 1, total: 3 });
  });
});
