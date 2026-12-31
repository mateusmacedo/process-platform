import type {
  SuggestionOperation,
  SuggestionPart,
} from '@/shared/api/assistance-contract';
import type { Graph, GraphNode } from '../../model/blocks';
import { writePresence } from '../../model/condition-builder';
import type { ProcessDocument } from '../../model/document';
import { writeFieldRule } from '../../model/field-visibility-rule';
import {
  type MaterializeParams,
  materialize,
  type PendingItem,
} from './materialize';

type Values = Partial<SuggestionOperation> & Pick<SuggestionOperation, 'type'>;

function part(seq: number, values: Values, replaces = 0): SuggestionPart {
  const operation: SuggestionOperation = {
    id: '',
    nodeId: '',
    port: '',
    targetId: '',
    edgeId: '',
    branchId: '',
    fieldId: '',
    kind: '',
    label: '',
    source: '',
    fieldType: '',
    key: '',
    required: false,
    options: [],
    dataNodeId: '',
    dataKey: '',
    operator: '',
    value: '',
    assignee: '',
    ...values,
  };
  return {
    seq,
    kind: replaces === 0 ? 'operation' : 'revision',
    understanding: '',
    sourceExcerpt: '',
    replaces,
    reason: '',
    explained: false,
    content: { operations: [operation], openQuestions: [] },
  };
}

function partsOf(...proposed: readonly Values[]): SuggestionPart[] {
  return proposed.map((values, index) => part(index + 1, values));
}

function step(id: string, kind: string, label = id): Values {
  return { type: 'addStep', id, kind, label };
}

function link(nodeId: string, targetId: string, port = ''): Values {
  return { type: 'connect', nodeId, targetId, port };
}

const EMPTY: ProcessDocument = {
  version: 2,
  lanes: [],
  graph: { nodes: [], edges: [] },
};

const EXISTING: ProcessDocument = {
  ...EMPTY,
  graph: {
    nodes: [
      {
        id: 'start',
        type: 'start',
        position: { x: 0, y: 0 },
        data: { label: 'Início' },
      },
      {
        id: 'end',
        type: 'end',
        position: { x: 0, y: 128 },
        data: { label: 'Fim' },
      },
    ],
    edges: [
      {
        id: 'e1',
        source: 'start',
        sourceHandle: 'out',
        target: 'end',
        targetHandle: 'in',
      },
    ],
  },
};

function build(
  parts: readonly SuggestionPart[],
  overrides: Partial<MaterializeParams> = {},
) {
  let next = 0;
  return materialize({
    document: EMPTY,
    parts,
    levelPath: [],
    createId: () => {
      next += 1;
      return `id-${next}`;
    },
    ...overrides,
  });
}

function named(graph: Graph, label: string): GraphNode {
  const found = graph.nodes.find((node) => node.data.label === label);
  if (found === undefined) {
    throw new Error(`bloco ausente: ${label}`);
  }
  return found;
}

function connectionsOf({ nodes, edges }: Graph): string[] {
  const names = new Map<string, string>();
  for (const node of nodes) {
    names.set(node.id, node.data.label);
    for (const branch of node.data.branches ?? []) {
      names.set(branch.id, branch.label);
    }
  }
  return edges.map((edge) => {
    const port = names.get(edge.sourceHandle ?? '') ?? edge.sourceHandle;
    return `${names.get(edge.source)}.${port}>${names.get(edge.target)}`;
  });
}

function insert(kind: string, edgeId: string, port = ''): Values {
  return { type: 'insertStep', id: 'n9', kind, label: 'Novo', edgeId, port };
}

describe('materialize: inserir numa ligação', () => {
  it('parte a ligação do documento e sai pela primeira porta', () => {
    const { document } = build(partsOf(insert('human-task', 'e1')), {
      document: EXISTING,
    });

    expect(connectionsOf(document.graph)).toEqual([
      'Início.out>Novo',
      'Novo.out>Fim',
    ]);
  });

  it('sai pela porta pedida', () => {
    const { document } = build(partsOf(insert('approval', 'e1', 'rejected')), {
      document: EXISTING,
    });

    expect(connectionsOf(document.graph)).toContain('Novo.rejected>Fim');
  });

  it('parte uma ligação da própria proposta, citada por origem e porta', () => {
    const parts = partsOf(
      step('n1', 'start'),
      step('n2', 'end'),
      link('n1', 'n2', 'out'),
      insert('human-task', 'n1/out'),
    );

    const { document } = build(parts);

    expect(connectionsOf(document.graph)).toEqual([
      'n1.out>Novo',
      'Novo.out>n2',
    ]);
  });

  it('cria o bloco sem ligar quando a ligação não existe', () => {
    const { document } = build(partsOf(insert('human-task', 'sumiu')), {
      document: EXISTING,
    });

    expect(named(document.graph, 'Novo')).toBeDefined();
    expect(document.graph.edges).toEqual(EXISTING.graph.edges);
  });
});

describe('materialize: o que a proposta cita e o painel não tem', () => {
  it('ignora o tipo de bloco desconhecido e o que aponta para ele', () => {
    const parts = partsOf(
      step('n1', 'start'),
      step('n2', 'teleporte'),
      link('n1', 'n2'),
      link('n2', 'n1'),
      { type: 'addBranch', id: 'b1', nodeId: 'n2', label: 'Ramo' },
      { type: 'addField', id: 'f1', nodeId: 'n2', label: 'Campo' },
      { type: 'setFieldRule', nodeId: 'n2', fieldId: 'f1' },
      { type: 'setDefaultBranch', nodeId: 'n2', branchId: 'b1' },
      { type: 'setBranchComparison', nodeId: 'n2', branchId: 'b1' },
      { type: 'setAssignee', nodeId: 'n2', assignee: 'Compras' },
    );

    const { document, pending } = build(parts);

    expect(document.graph.nodes.map((node) => node.data.label)).toEqual(['n1']);
    expect(document.graph.edges).toEqual([]);
    expect(pending).toEqual([]);
  });

  it('não muda nada num nível que não existe', () => {
    const result = build(partsOf(step('n1', 'start')), {
      levelPath: ['sumiu'],
    });

    expect(result.document).toBe(EMPTY);
    expect(result.origins).toEqual([]);
  });

  it('não repete a mesma ligação', () => {
    const parts = partsOf(
      step('n1', 'start'),
      step('n2', 'end'),
      link('n1', 'n2'),
      link('n1', 'n2', 'out'),
    );

    expect(build(parts).document.graph.edges).toHaveLength(1);
  });
});

function conditionsOf(pending: readonly PendingItem[]) {
  return pending.filter((item) => item.kind === 'condition');
}

const FORM: readonly Values[] = [
  step('n1', 'human-task', 'Pedido'),
  {
    type: 'addField',
    id: 'f1',
    nodeId: 'n1',
    label: 'Área',
    fieldType: 'choice',
    key: 'area',
    options: ['TI', 'RH'],
  },
  { type: 'addField', id: 'f2', nodeId: 'n1', label: 'Detalhe', key: 'det' },
  step('n2', 'decision', 'Tem área?'),
  { type: 'addBranch', id: 'b1', nodeId: 'n2', label: 'Sim' },
];

function comparison(operator: string, dataNodeId = 'n1'): Values {
  return {
    type: 'setBranchComparison',
    nodeId: 'n2',
    branchId: 'b1',
    dataNodeId,
    dataKey: 'area',
    operator,
    value: 'TI',
  };
}

function rule(operator: string): Values {
  return {
    type: 'setFieldRule',
    nodeId: 'n1',
    fieldId: 'f2',
    dataKey: 'area',
    operator,
  };
}

describe('materialize: campos, regras e comparações', () => {
  it('cria o campo de escolha com as opções', () => {
    const { document } = build(partsOf(...FORM));

    const [area, detail] = named(document.graph, 'Pedido').data.fields ?? [];

    expect(area).toMatchObject({ type: 'choice', options: ['TI', 'RH'] });
    expect(detail).toMatchObject({ type: 'text' });
    expect(detail).not.toHaveProperty('options');
  });

  it.each([
    ['filled', true],
    ['empty', false],
  ])('escreve %s na regra do campo e no ramo', (operator, filled) => {
    const parts = partsOf(...FORM, rule(operator), comparison(operator));

    const { document, pending } = build(parts);

    const [, detail] = named(document.graph, 'Pedido').data.fields ?? [];
    expect(detail?.visibleWhen).toBe(
      writeFieldRule({ kind: 'presence', name: 'area', filled }),
    );
    const [branch] = named(document.graph, 'Tem área?').data.branches ?? [];
    expect(branch?.condition).toContain(
      writePresence({ reference: 'etapas.pedido.area', filled }),
    );
    expect(conditionsOf(pending)).toEqual([]);
  });

  it('deixa sem regra o operador desconhecido e marca o ramo pendente', () => {
    const parts = partsOf(...FORM, rule('parecido'), comparison('parecido'));

    const { document, pending } = build(parts);

    const [, detail] = named(document.graph, 'Pedido').data.fields ?? [];
    expect(detail).not.toHaveProperty('visibleWhen');
    expect(conditionsOf(pending)).toEqual([
      { kind: 'condition', ref: { nodeId: 'n2', branchId: 'b1' } },
    ]);
  });

  it('marca pendente o ramo que lê um bloco que não existe', () => {
    const { pending } = build(partsOf(...FORM, comparison('==', 'sumiu')));

    expect(conditionsOf(pending)).toEqual([
      { kind: 'condition', ref: { nodeId: 'n2', branchId: 'b1' } },
    ]);
  });
});

describe('materialize: revisões e aceite em parte', () => {
  it('a revisão de uma revisão substitui o mesmo bloco', () => {
    const parts = [
      part(1, step('n1', 'human-task', 'Primeiro')),
      part(2, step('n1', 'human-task', 'Segundo'), 1),
      part(3, step('n1', 'human-task', 'Terceiro'), 2),
    ];

    const { document } = build(parts);

    expect(document.graph.nodes.map((node) => node.data.label)).toEqual([
      'Terceiro',
    ]);
  });

  it('não retira o ramo desmarcado sozinho, que acompanha a decisão', () => {
    const { document } = build(partsOf(...FORM), {
      excluded: [{ nodeId: 'n2', branchId: 'b1' }],
    });

    expect(named(document.graph, 'Tem área?').data.branches).toHaveLength(1);
  });
});
