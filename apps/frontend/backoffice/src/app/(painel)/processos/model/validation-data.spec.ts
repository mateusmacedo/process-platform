import type { StepField } from '@/shared/process/fields';

import type { BlockData, Graph, GraphNode } from './blocks';
import { block, link } from './test-graph';
import { findIssues } from './validation';
import { dataIssues } from './validation-data';

const amount: StepField = {
  id: 'f-valor',
  label: 'Valor',
  type: 'number',
  required: true,
};

const order = block({
  id: 'pedido',
  type: 'human-task',
  data: { label: 'Pedido', fields: [amount] },
});

interface DecisionParams {
  readonly high?: string;
  readonly data?: Partial<BlockData>;
}

function decision(params: DecisionParams = {}): GraphNode {
  return block({
    id: 'decisao',
    type: 'decision',
    data: {
      label: 'Valor alto?',
      automatic: true,
      branches: [
        { id: 'alto', label: 'Alto', condition: params.high },
        { id: 'baixo', label: 'Baixo' },
      ],
      defaultBranchId: 'baixo',
      ...params.data,
    },
  });
}

/** Canvas com o Início, o pedido e o bloco em teste, nessa ordem do fluxo. */
function flowWith(subject: GraphNode): Graph {
  return {
    nodes: [block({ id: 'start', type: 'start' }), order, subject],
    edges: [
      link({ source: 'start', target: 'pedido' }),
      link({ source: 'pedido', target: subject.id }),
    ],
  };
}

function messagesOf(graph: Graph): readonly string[] {
  return dataIssues({ graph }).map(
    (issue) => `${issue.severity}: ${issue.message}`,
  );
}

describe('dataIssues: chaves', () => {
  it('não aponta nada no bloco sem chave escrita nem expressão', () => {
    expect(messagesOf(flowWith(block({ id: 'x', type: 'task' })))).toEqual([]);
  });

  it('aponta a chave do bloco fora do formato e a usada por mais de um bloco', () => {
    const graph: Graph = {
      nodes: [
        block({
          id: 'a',
          type: 'task',
          data: { label: 'A', key: 'Minha chave' },
        }),
        block({ id: 'b', type: 'task', data: { label: 'B', key: 'igual' } }),
        block({ id: 'c', type: 'task', data: { label: 'C', key: 'igual' } }),
      ],
      edges: [],
    };

    expect(messagesOf(graph)).toEqual([
      'error: A: a chave "Minha chave" não serve; use letras minúsculas, números e "_", começando por letra.',
      'error: B: a chave "igual" é usada por mais de um bloco.',
      'error: C: a chave "igual" é usada por mais de um bloco.',
    ]);
  });

  it('aponta a chave do campo fora do formato, reservada e repetida', () => {
    const fields: readonly StepField[] = [
      { ...amount, id: 'f1', key: '1valor' },
      { ...amount, id: 'f2', label: 'Parecer', key: 'parecer' },
      { ...amount, id: 'f3', label: 'Total', key: 'total' },
      { ...amount, id: 'f4', label: 'Soma', key: 'total' },
    ];
    const graph = flowWith(
      block({ id: 'x', type: 'task', data: { label: 'X', fields } }),
    );

    expect(messagesOf(graph)).toEqual([
      'error: X: a chave "1valor" do campo Valor não serve; use letras minúsculas, números e "_", começando por letra.',
      'error: X: a chave "parecer" do campo Parecer é reservada.',
      'error: X: a chave "total" é usada por mais de um campo.',
    ]);
  });
});

describe('dataIssues: decisão automática', () => {
  it('aceita a condição que lê um dado de um bloco anterior', () => {
    const graph = flowWith(decision({ high: 'etapas.pedido.valor > 1000' }));

    expect(messagesOf(graph)).toEqual([]);
  });

  it('não confere a condição da decisão que uma pessoa escolhe', () => {
    const subject = decision({
      high: 'acima de mil',
      data: { automatic: false },
    });

    expect(messagesOf(flowWith(subject))).toEqual([]);
  });

  it('pede a condição do ramo que não é o padrão e avisa a falta do caminho padrão', () => {
    const subject = decision({ data: { defaultBranchId: undefined } });

    expect(messagesOf(flowWith(subject))).toEqual([
      'error: Valor alto?: o ramo Alto precisa de uma condição para a decisão seguir sozinha.',
      'error: Valor alto?: o ramo Baixo precisa de uma condição para a decisão seguir sozinha.',
      'warning: Valor alto?: sem caminho padrão, uma pessoa escolhe quando nenhuma condição for atendida.',
    ]);
  });

  it('aponta o erro de escrita, com o ramo no problema', () => {
    const issues = dataIssues({
      graph: flowWith(decision({ high: 'etapas.pedido.valor >' })),
    });

    expect(issues).toEqual([
      {
        key: 'rule-condition:decisao:alto',
        nodeId: 'decisao',
        branchId: 'alto',
        severity: 'error',
        message:
          'Valor alto?: a condição do ramo Alto: A expressão tem um erro de escrita perto da posição 21.',
      },
    ]);
  });

  it('aponta o bloco, o dado e a origem que não existem', () => {
    const cases: readonly (readonly [string, string])[] = [
      ['etapas.compra.valor > 1', 'não existe bloco com a chave "compra"'],
      ['etapas.pedido.total > 1', 'o bloco Pedido não tem o dado "total"'],
      ['etapas.pedido > 1', 'leia um dado como etapas.<bloco>.<dado>'],
      [
        'valor > 1',
        '"valor" não é um dado conhecido; use etapas.<bloco>.<dado>',
      ],
      ['entrada.limite > 1', '"entrada" só existe dentro de um subprocesso'],
    ];

    for (const [high, text] of cases) {
      expect(messagesOf(flowWith(decision({ high })))).toEqual([
        `error: Valor alto?: a condição do ramo Alto: ${text}.`,
      ]);
    }
  });

  it('avisa quando o bloco lido pode não ter rodado antes', () => {
    const later = block({
      id: 'depois',
      type: 'human-task',
      data: { label: 'Depois', fields: [amount] },
    });
    const base = flowWith(decision({ high: 'etapas.depois.valor > 1' }));
    const graph: Graph = {
      nodes: [...base.nodes, later],
      edges: [
        ...base.edges,
        link({ source: 'decisao', target: 'depois', sourceHandle: 'alto' }),
      ],
    };

    expect(messagesOf(graph)).toEqual([
      'warning: Valor alto?: a condição do ramo Alto: o bloco Depois pode não ter rodado antes.',
    ]);
  });
});

describe('dataIssues: valor inicial e subprocesso', () => {
  it('confere a expressão do valor inicial de cada campo', () => {
    const fields: readonly StepField[] = [
      {
        ...amount,
        id: 'f1',
        label: 'Total',
        initial: 'etapas.pedido.valor * 2',
      },
      {
        ...amount,
        id: 'f2',
        label: 'Desconto',
        initial: 'etapas.pedido.desconto',
      },
    ];
    const graph = flowWith(
      block({ id: 'x', type: 'task', data: { label: 'X', fields } }),
    );

    expect(messagesOf(graph)).toEqual([
      'error: X: o valor inicial do campo Desconto: o bloco Pedido não tem o dado "desconto".',
    ]);
  });

  function analysis(data: Partial<BlockData>): GraphNode {
    const grade: StepField = {
      id: 'f-nota',
      label: 'Nota',
      type: 'number',
      required: true,
    };
    return block({
      id: 'analise',
      type: 'subprocess',
      data: {
        label: 'Análise',
        process: {
          nodes: [
            block({ id: 'comeco', type: 'start' }),
            block({
              id: 'avaliar',
              type: 'task',
              data: { label: 'Avaliar', fields: [grade] },
            }),
            block({ id: 'fim', type: 'end', data: { outcome: 'completed' } }),
          ],
          edges: [
            link({ source: 'comeco', target: 'avaliar' }),
            link({ source: 'avaliar', target: 'fim' }),
          ],
        },
        ...data,
      },
    });
  }

  it('aceita a entrada que lê o canvas de fora e a saída que lê o de dentro e as entradas', () => {
    const subject = analysis({
      dataInputs: [
        { id: 'i1', key: 'minimo', expression: 'etapas.pedido.valor / 100' },
      ],
      dataOutputs: [
        {
          id: 'o1',
          key: 'passou',
          expression: 'etapas.avaliar.nota >= entrada.minimo',
        },
      ],
    });

    expect(messagesOf(flowWith(subject))).toEqual([]);
  });

  it('aponta a chave que falta ou se repete, a expressão vazia e o dado que não existe', () => {
    const subject = analysis({
      dataInputs: [
        { id: 'i1', key: '', expression: 'etapas.pedido.valor' },
        { id: 'i2', key: 'minimo', expression: '' },
        { id: 'i3', key: 'minimo', expression: 'etapas.avaliar.nota' },
      ],
      dataOutputs: [
        {
          id: 'o1',
          key: 'passou',
          expression: 'etapas.pedido.valor > entrada.maximo',
        },
      ],
    });

    expect(messagesOf(flowWith(subject))).toEqual([
      'error: Análise: a entrada 1 precisa de uma chave; use letras minúsculas, números e "_", começando por letra.',
      'error: Análise: a entrada "minimo" precisa de uma expressão.',
      'error: Análise: a chave "minimo" é usada por mais de uma entrada.',
      'error: Análise: a entrada "minimo": não existe bloco com a chave "avaliar".',
      'error: Análise: a saída "passou": não existe bloco com a chave "pedido".',
    ]);
  });

  it('dentro do subprocesso, aceita a entrada declarada e aponta a que não foi', () => {
    const inner: Graph = {
      nodes: [
        block({ id: 'comeco', type: 'start' }),
        block({
          id: 'conferir',
          type: 'decision',
          data: {
            label: 'Conferir',
            automatic: true,
            branches: [
              { id: 'sim', label: 'Sim', condition: 'entrada.minimo > 5' },
              {
                id: 'talvez',
                label: 'Talvez',
                condition: 'entrada.maximo > 5',
              },
              { id: 'nao', label: 'Não' },
            ],
            defaultBranchId: 'nao',
          },
        }),
      ],
      edges: [link({ source: 'comeco', target: 'conferir' })],
    };
    const subject = analysis({
      process: inner,
      dataInputs: [
        { id: 'i1', key: 'minimo', expression: 'etapas.pedido.valor' },
      ],
    });

    const messages = findIssues(flowWith(subject)).map(
      (issue) => issue.message,
    );

    const summarized = messages.some((message) =>
      message.startsWith('Análise: o canvas interno tem'),
    );
    expect(summarized).toBe(true);
    expect(
      dataIssues({ graph: inner, owner: subject }).map(
        (issue) => issue.message,
      ),
    ).toEqual([
      'Conferir: a condição do ramo Talvez: o subprocesso não declara a entrada "maximo".',
    ]);
  });
});
