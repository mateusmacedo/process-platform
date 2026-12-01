import type { StepField } from '@/shared/process/fields';

import type { Graph } from './blocks';
import {
  fieldKeys,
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

describe('fieldKeys', () => {
  it('sugere a chave pelo nome do campo ou pela posição dele, e numera a repetida', () => {
    const fields: readonly StepField[] = [
      amount,
      { id: 'f2', label: 'Valor do pedido', type: 'text', required: false },
      { id: 'f3', label: '  ', type: 'text', required: false },
      {
        id: 'f4',
        label: 'Prazo',
        type: 'date',
        required: false,
        key: 'entrega',
      },
    ];

    expect([...fieldKeys(fields)]).toEqual([
      ['f-valor', 'valor_do_pedido'],
      ['f2', 'valor_do_pedido_2'],
      ['f3', 'campo_3'],
      ['f4', 'entrega'],
    ]);
  });

  it('desvia das chaves que o motor preenche em toda etapa', () => {
    const fields: readonly StepField[] = [
      { id: 'f1', label: 'Parecer', type: 'long-text', required: false },
      { id: 'f2', label: 'Outro', type: 'text', required: false, key: 'saida' },
    ];

    expect([...fieldKeys(fields).values()]).toEqual(['parecer_2', 'saida_2']);
  });
});

describe('offeredSteps', () => {
  it('lista os dados de cada bloco: campos, saídas do subprocesso, caminho seguido e parecer', () => {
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
          data: { label: 'Consultar', fields: [amount] },
        }),
      ],
      edges: [],
    };

    expect(offeredSteps(graph)).toEqual([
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
        data: [
          {
            key: 'valor_do_pedido',
            label: 'Valor do pedido',
            type: 'number',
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
