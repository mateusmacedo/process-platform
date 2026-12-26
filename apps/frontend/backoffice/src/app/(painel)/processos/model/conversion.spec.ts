import type { Graph } from './blocks';
import {
  conversionReport,
  convertBlock,
  FIELDS_BY_KIND,
  fieldLabel,
} from './conversion';
import { block, link } from './test-graph';

const graph: Graph = {
  nodes: [
    block({ id: 'start', type: 'start' }),
    block({
      id: 'step',
      type: 'task',
      data: { label: 'Analisar pedido', description: 'Conferir dados.' },
    }),
    block({ id: 'end', type: 'end' }),
  ],
  edges: [
    link({ source: 'start', target: 'step' }),
    link({ source: 'step', target: 'end' }),
  ],
};

const withFields: Graph = {
  nodes: [
    block({
      id: 'step',
      type: 'task',
      data: {
        fields: [{ id: 'f', label: 'Valor', type: 'number', required: true }],
      },
    }),
  ],
  edges: [],
};

describe('campos de cada tipo', () => {
  it('dá à Aprovação descrição, chave, papel, responsável, candidatos, instruções, prazo, política de vencimento, marco do quadro, campos a preencher, compensação, assunto, prioridade e repetição', () => {
    expect(FIELDS_BY_KIND.approval).toEqual([
      'description',
      'key',
      'role',
      'assignee',
      'candidates',
      'instructions',
      'dueIn',
      'onExpiry',
      'expiryAssignee',
      'milestone',
      'fields',
      'compensation',
      'compensationAssignee',
      'subject',
      'priority',
      'repetition',
    ]);
  });

  it('põe a política de vencimento e o responsável dela logo depois do prazo, na tarefa humana', () => {
    const fields = FIELDS_BY_KIND['human-task'];

    expect(fields.indexOf('onExpiry')).toBe(fields.indexOf('dueIn') + 1);
    expect(fields.indexOf('expiryAssignee')).toBe(fields.indexOf('dueIn') + 2);
    expect(fieldLabel({ kind: 'human-task', field: 'onExpiry' })).toBe(
      'Quando o prazo vencer',
    );
    expect(fieldLabel({ kind: 'approval', field: 'expiryAssignee' })).toBe(
      'Responsável da reatribuição',
    );
  });

  it('põe a propagação do cancelamento do Subprocesso logo depois da chamada, com o nome da tela', () => {
    const fields = FIELDS_BY_KIND.subprocess;

    expect(fields.indexOf('cancelPropagation')).toBe(
      fields.indexOf('called') + 1,
    );
    expect(fieldLabel({ kind: 'subprocess', field: 'cancelPropagation' })).toBe(
      'Se a execução mãe for cancelada',
    );
  });

  it.each([
    'human-task',
    'approval',
    'automated-task',
    'send-message',
  ] as const)(
    'dá à etapa %s a compensação e quem desfaz, nesta ordem',
    (kind) => {
      const fields = FIELDS_BY_KIND[kind];

      expect(fields.indexOf('compensationAssignee')).toBe(
        fields.indexOf('compensation') + 1,
      );
      expect(fields.indexOf('compensation')).toBeGreaterThan(-1);
      expect(fieldLabel({ kind, field: 'compensation' })).toBe(
        'Como desfazer esta etapa se o processo for cancelado',
      );
      expect(fieldLabel({ kind, field: 'compensationAssignee' })).toBe(
        'Quem desfaz',
      );
    },
  );

  it('deixa a compensação fora dos tipos que não são de atividade nem de pessoa', () => {
    for (const kind of [
      'task',
      'timer',
      'wait-event',
      'subprocess',
      'end',
    ] as const) {
      expect(FIELDS_BY_KIND[kind]).not.toContain('compensation');
      expect(FIELDS_BY_KIND[kind]).not.toContain('compensationAssignee');
    }
  });

  it('deixa a propagação do cancelamento fora dos tipos que não chamam outro processo', () => {
    for (const kind of ['task', 'human-task', 'timer', 'end'] as const) {
      expect(FIELDS_BY_KIND[kind]).not.toContain('cancelPropagation');
    }
  });

  it('deixa a política de vencimento fora dos tipos que não têm prazo de atendimento', () => {
    for (const kind of ['task', 'wait-event', 'timer', 'subprocess'] as const) {
      expect(FIELDS_BY_KIND[kind]).not.toContain('onExpiry');
      expect(FIELDS_BY_KIND[kind]).not.toContain('expiryAssignee');
    }
  });

  it('põe o responsável da Tarefa humana logo depois do papel, como o catálogo do serviço', () => {
    const fields = FIELDS_BY_KIND['human-task'];

    expect(fields.indexOf('assignee')).toBe(fields.indexOf('role') + 1);
    expect(fieldLabel({ kind: 'human-task', field: 'assignee' })).toBe(
      'Responsável',
    );
    expect(fieldLabel({ kind: 'approval', field: 'assignee' })).toBe(
      'Responsável',
    );
  });

  it('chama o papel da Aprovação de papel aprovador e mantém os outros nomes', () => {
    expect(fieldLabel({ kind: 'approval', field: 'role' })).toBe(
      'Papel aprovador',
    );
    expect(fieldLabel({ kind: 'approval', field: 'dueIn' })).toBe(
      'Prazo de atendimento',
    );
    expect(fieldLabel({ kind: 'human-task', field: 'role' })).toBe(
      'Papel responsável',
    );
  });
});

describe('conversionReport', () => {
  it('não acusa perda ao converter Etapa em Tarefa humana', () => {
    expect(
      conversionReport({ graph, nodeId: 'step', to: 'human-task' }),
    ).toEqual({ lostFields: [], lostEdgeIds: [], lostNodeIds: [] });
  });

  it('lista campos preenchidos e conexões sem lugar no tipo novo', () => {
    const report = conversionReport({ graph, nodeId: 'step', to: 'start' });

    expect(report.lostFields).toEqual(['Descrição']);
    expect(report.lostEdgeIds).toEqual(['start-out-step']);
  });

  it('mantém os campos na Tarefa humana e avisa a perda na automatizada e no tipo que não os tem', () => {
    const toHuman = conversionReport({
      graph: withFields,
      nodeId: 'step',
      to: 'human-task',
    });
    const toAutomated = conversionReport({
      graph: withFields,
      nodeId: 'step',
      to: 'automated-task',
    });
    const toStart = conversionReport({
      graph: withFields,
      nodeId: 'step',
      to: 'start',
    });

    expect(toHuman.lostFields).toEqual([]);
    expect(toAutomated.lostFields).toEqual(['Campos a preencher']);
    expect(toStart.lostFields).toEqual(['Campos a preencher']);
  });

  it('usa o nome que o campo tem no tipo de origem', () => {
    const approval: Graph = {
      nodes: [
        block({ id: 'ok', type: 'approval', data: { role: 'Diretoria' } }),
      ],
      edges: [],
    };

    expect(
      conversionReport({ graph: approval, nodeId: 'ok', to: 'task' })
        .lostFields,
    ).toEqual(['Papel aprovador']);
  });

  it('avisa a perda do responsável, do prazo e da conexão do prazo expirado ao sair da Tarefa humana', () => {
    const timed: Graph = {
      nodes: [
        block({
          id: 'fill',
          type: 'human-task',
          data: {
            assignee: { kind: 'role', id: 'r-1' },
            dueIn: { amount: 2, unit: 'days' },
          },
        }),
        block({ id: 'next', type: 'end' }),
        block({ id: 'late', type: 'end' }),
      ],
      edges: [
        link({ source: 'fill', target: 'next' }),
        link({ source: 'fill', target: 'late', sourceHandle: 'expired' }),
      ],
    };

    const report = conversionReport({
      graph: timed,
      nodeId: 'fill',
      to: 'task',
    });
    const converted = convertBlock({
      graph: timed,
      nodeId: 'fill',
      to: 'task',
    });

    expect(report.lostFields).toEqual(['Responsável', 'Prazo de atendimento']);
    expect(report.lostEdgeIds).toEqual(['fill-expired-late']);
    expect(converted.nodes[0]?.data.assignee).toBeUndefined();
    expect(converted.edges.map((edge) => edge.id)).toEqual(['fill-out-next']);
  });

  it('mantém os candidatos ao converter em Aprovação e avisa a perda ao sair das tarefas de pessoa', () => {
    const shared: Graph = {
      nodes: [
        block({
          id: 'fill',
          type: 'human-task',
          data: { candidates: [{ kind: 'group', id: 'g-1' }] },
        }),
      ],
      edges: [],
    };

    const approval = { graph: shared, nodeId: 'fill', to: 'approval' } as const;
    expect(conversionReport(approval).lostFields).toEqual([]);
    expect(convertBlock(approval).nodes[0]?.data.candidates).toEqual([
      { kind: 'group', id: 'g-1' },
    ]);

    const task = { graph: shared, nodeId: 'fill', to: 'task' } as const;
    expect(conversionReport(task).lostFields).toEqual(['Candidatos']);
    expect(convertBlock(task).nodes[0]?.data.candidates).toBeUndefined();
  });

  it('mantém o responsável, o prazo e a conexão do prazo expirado ao converter em Aprovação', () => {
    const timed: Graph = {
      nodes: [
        block({
          id: 'fill',
          type: 'human-task',
          data: {
            assignee: { kind: 'card-assignee' },
            dueIn: { amount: 2, unit: 'days' },
          },
        }),
        block({ id: 'late', type: 'end' }),
      ],
      edges: [
        link({ source: 'fill', target: 'late', sourceHandle: 'expired' }),
      ],
    };

    expect(
      conversionReport({ graph: timed, nodeId: 'fill', to: 'approval' }),
    ).toEqual({ lostFields: [], lostEdgeIds: [], lostNodeIds: [] });
  });

  it('mantém as exceções presas ao converter em Aprovação', () => {
    const withException: Graph = {
      nodes: [
        block({ id: 'work', type: 'human-task' }),
        { ...block({ id: 'late', type: 'exception' }), parentId: 'work' },
        block({ id: 'end', type: 'end' }),
      ],
      edges: [link({ source: 'work', target: 'end' })],
    };

    const report = conversionReport({
      graph: withException,
      nodeId: 'work',
      to: 'approval',
    });

    expect(report.lostNodeIds).toEqual([]);
    expect(report.lostEdgeIds).toEqual(['work-out-end']);
  });

  it('lista os eventos de borda presos quando o tipo novo não é uma atividade', () => {
    const withException: Graph = {
      nodes: [
        block({ id: 'work', type: 'automated-task' }),
        { ...block({ id: 'failure', type: 'exception' }), parentId: 'work' },
      ],
      edges: [],
    };

    expect(
      conversionReport({ graph: withException, nodeId: 'work', to: 'timer' })
        .lostNodeIds,
    ).toEqual(['failure']);
    expect(
      conversionReport({ graph: withException, nodeId: 'work', to: 'task' })
        .lostNodeIds,
    ).toEqual([]);
  });
});

describe('convertBlock', () => {
  it('troca o tipo e preserva id, dados compatíveis e conexões', () => {
    const result = convertBlock({
      graph,
      nodeId: 'step',
      to: 'automated-task',
    });
    const converted = result.nodes.find((node) => node.id === 'step');

    expect(converted?.type).toBe('automated-task');
    expect(converted?.data).toMatchObject({
      label: 'Analisar pedido',
      description: 'Conferir dados.',
    });
    expect(result.edges).toEqual(graph.edges);
  });

  it('tira o que o relatório aponta como perdido', () => {
    const result = convertBlock({ graph, nodeId: 'step', to: 'start' });
    const converted = result.nodes.find((node) => node.id === 'step');

    expect(converted?.data.description).toBeUndefined();
    expect(result.edges.map((edge) => edge.id)).toEqual(['step-out-end']);
  });

  it('tira os campos a preencher quando o tipo novo não os tem', () => {
    const result = convertBlock({
      graph: withFields,
      nodeId: 'step',
      to: 'start',
    });

    expect(result.nodes[0]?.data.fields).toBeUndefined();
  });

  it('tira os campos da Tarefa automatizada, cujo resultado é a saída da atividade', () => {
    const result = convertBlock({
      graph: withFields,
      nodeId: 'step',
      to: 'automated-task',
    });

    expect(result.nodes[0]?.data.fields).toBeUndefined();
  });

  it('devolve o mesmo grafo quando o tipo não muda', () => {
    expect(convertBlock({ graph, nodeId: 'step', to: 'task' })).toBe(graph);
  });
});
