import type { StepField } from '@/shared/process/fields';

import type { Graph } from './blocks';
import {
  type ActivityCall,
  hasDataKey,
  offeredSteps,
  stepKeys,
  upstreamIds,
} from './data-catalog';
import { block, decisionBranches, link } from './test-graph';

const amount: StepField = {
  id: 'f-valor',
  label: 'Valor do pedido',
  type: 'number',
  required: true,
};

describe('hasDataKey', () => {
  it('dá chave aos blocos que produzem dado e não aos de passagem', () => {
    const keyed = [
      'task',
      'human-task',
      'approval',
      'decision',
      'subprocess',
    ] as const;
    const plain = [
      'start',
      'end',
      'merge',
      'timer',
      'parallel-split',
      'annotation',
    ] as const;

    for (const kind of keyed) {
      expect(hasDataKey(kind)).toBe(true);
    }
    for (const kind of plain) {
      expect(hasDataKey(kind)).toBe(false);
    }
  });
});

describe('stepKeys', () => {
  it('usa a chave escrita quando ela serve e, sem ela, a sugerida pelo título', () => {
    const graph: Graph = {
      nodes: [
        block({ id: 'start', type: 'start' }),
        block({ id: 'a', type: 'task', data: { label: 'Pedido de compra' } }),
        block({
          id: 'b',
          type: 'task',
          data: { label: 'Analisar', key: 'analise' },
        }),
        block({
          id: 'c',
          type: 'task',
          data: { label: 'Revisão', key: 'Não Serve' },
        }),
      ],
      edges: [],
    };

    expect([...stepKeys(graph)]).toEqual([
      ['a', 'pedido_de_compra'],
      ['b', 'analise'],
      ['c', 'revisao'],
    ]);
  });

  it('numera a chave repetida, na ordem do desenho', () => {
    const graph: Graph = {
      nodes: [
        block({ id: 'a', type: 'task', data: { label: 'Analisar' } }),
        block({ id: 'b', type: 'task', data: { label: 'Analisar' } }),
        block({
          id: 'c',
          type: 'task',
          data: { label: 'Outro', key: 'analisar' },
        }),
      ],
      edges: [],
    };

    expect([...stepKeys(graph).values()]).toEqual([
      'analisar',
      'analisar_2',
      'analisar_3',
    ]);
  });
});

describe('offeredSteps', () => {
  it('lista os dados de cada bloco: campos, saídas do subprocesso, resultado da atividade, caminho seguido e parecer', () => {
    const graph: Graph = {
      nodes: [
        block({ id: 'start', type: 'start' }),
        block({
          id: 'a',
          type: 'human-task',
          data: { label: 'Pedido', fields: [amount] },
        }),
        block({ id: 'b', type: 'approval', data: { label: 'Aprovar' } }),
        block({
          id: 'c',
          type: 'decision',
          data: { label: 'Valor alto?', branches: decisionBranches },
        }),
        block({
          id: 'd',
          type: 'subprocess',
          data: {
            label: 'Análise',
            dataOutputs: [
              { id: 'o1', key: 'passou', expression: 'true' },
              { id: 'o2', key: 'passou', expression: 'false' },
              { id: 'o3', key: 'Sem Chave', expression: 'true' },
            ],
          },
        }),
        block({
          id: 'e',
          type: 'automated-task',
          data: {
            label: 'Consultar',
            activityType: 'http.request.v1',
            fields: [amount],
          },
        }),
      ],
      edges: [],
    };
    const activityResult = ({ activityType }: ActivityCall) =>
      activityType === 'http.request.v1'
        ? [{ key: 'status', label: 'Situação HTTP', type: 'number' as const }]
        : [];

    expect(offeredSteps({ graph, activityResult })).toEqual([
      {
        nodeId: 'a',
        key: 'pedido',
        name: 'Pedido',
        data: [
          {
            key: 'valor_do_pedido',
            label: 'Valor do pedido',
            type: 'number',
            fieldId: 'f-valor',
          },
        ],
      },
      {
        nodeId: 'b',
        key: 'aprovar',
        name: 'Aprovar',
        data: [
          { key: 'saida', label: 'Caminho seguido', type: 'text' },
          { key: 'parecer', label: 'Parecer', type: 'long-text' },
        ],
      },
      {
        nodeId: 'c',
        key: 'valor_alto',
        name: 'Valor alto?',
        data: [{ key: 'saida', label: 'Caminho seguido', type: 'text' }],
      },
      {
        nodeId: 'd',
        key: 'analise',
        name: 'Análise',
        data: [{ key: 'passou', label: 'passou', type: 'computed' }],
      },
      {
        nodeId: 'e',
        key: 'consultar',
        name: 'Consultar',
        data: [{ key: 'status', label: 'Situação HTTP', type: 'number' }],
      },
    ]);
  });
});

describe('offeredSteps: "para cada"', () => {
  it('oferece cada campo do resultado como a lista dos valores dos itens', () => {
    const graph: Graph = {
      nodes: [
        block({
          id: 'f',
          type: 'for-each',
          data: { label: 'Conferir', fields: [amount] },
        }),
      ],
      edges: [],
    };

    expect(offeredSteps({ graph })).toEqual([
      {
        nodeId: 'f',
        key: 'conferir',
        name: 'Conferir',
        data: [
          {
            key: 'valor_do_pedido',
            label: 'Valor do pedido',
            type: 'list',
            fieldId: 'f-valor',
          },
        ],
      },
    ]);
  });
});

describe('upstreamIds', () => {
  const graph: Graph = {
    nodes: [
      block({ id: 'start', type: 'start' }),
      block({ id: 'a', type: 'task' }),
      block({
        id: 'b',
        type: 'decision',
        data: { branches: decisionBranches },
      }),
      block({ id: 'c', type: 'task' }),
      block({ id: 'd', type: 'task' }),
      block({ id: 'solto', type: 'task' }),
    ],
    edges: [
      link({ source: 'start', target: 'a' }),
      link({ source: 'a', target: 'b' }),
      link({ source: 'b', target: 'c', sourceHandle: 'yes' }),
      link({ source: 'b', target: 'd', sourceHandle: 'no' }),
      link({ source: 'd', target: 'a' }),
    ],
  };

  it('devolve os blocos por onde o fluxo pode ter passado antes', () => {
    expect([...upstreamIds({ graph, nodeId: 'c' })].sort()).toEqual([
      'a',
      'b',
      'd',
      'start',
    ]);
  });

  it('inclui o próprio bloco só quando ele está num ciclo', () => {
    expect(upstreamIds({ graph, nodeId: 'a' }).has('a')).toBe(true);
    expect(upstreamIds({ graph, nodeId: 'c' }).has('c')).toBe(false);
  });

  it('não devolve nada para o bloco sem conexão chegando', () => {
    expect(upstreamIds({ graph, nodeId: 'solto' }).size).toBe(0);
  });
});

describe('offeredSteps: atividade', () => {
  it('não oferece nada do bloco de atividade sem o catálogo nem sem atividade escolhida', () => {
    const graph: Graph = {
      nodes: [
        block({
          id: 'e',
          type: 'send-message',
          data: { label: 'Avisar', activityType: 'email.send.v1' },
        }),
        block({ id: 'g', type: 'automated-task', data: { label: 'Chamar' } }),
      ],
      edges: [],
    };

    expect(offeredSteps({ graph })).toEqual([
      { nodeId: 'e', key: 'avisar', name: 'Avisar', data: [] },
      { nodeId: 'g', key: 'chamar', name: 'Chamar', data: [] },
    ]);
  });
});
