import described from '@org/contracts/conformance/described-process.json';
import type {
  SuggestionOperation,
  SuggestionPart,
} from '@/shared/api/assistance-contract';
import { kindOf } from '../../model/block-specs';
import type { GraphNode } from '../../model/blocks';
import { writeCondition } from '../../model/condition-builder';
import { stepKeys } from '../../model/data-catalog';
import type { ProcessDocument } from '../../model/document';
import { parseDocument, serializeDocument } from '../../model/draft';
import { writeFieldRule } from '../../model/field-visibility-rule';
import { outputPorts } from '../../model/ports';
import { itemKey } from './item-ref';
import { type MaterializeParams, materialize } from './materialize';

type Values = Partial<SuggestionOperation> & Pick<SuggestionOperation, 'type'>;

function operation(values: Values): SuggestionOperation {
  return {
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
}

type Proposed = readonly [values: Values, excerpt?: string];

function partsOf(proposed: readonly Proposed[]): SuggestionPart[] {
  return proposed.map(([values, excerpt = ''], index) => ({
    seq: index + 1,
    kind: 'operation',
    understanding: '',
    sourceExcerpt: excerpt,
    replaces: 0,
    reason: '',
    explained: false,
    content: { operations: [operation(values)], openQuestions: [] },
  }));
}

function step(id: string, kind: string, label: string): Values {
  return { type: 'addStep', id, kind, label };
}

function link(nodeId: string, port: string, targetId: string): Values {
  return { type: 'connect', nodeId, port, targetId };
}

function owner(nodeId: string, assignee: string): Values {
  return { type: 'setAssignee', nodeId, assignee };
}

const INFORMS = 'O solicitante informa o valor do pedido';
const URGENCY = 'Quando houver urgência, precisa justificar';
const HIGH = 'Os pedidos de valor alto passam pela Diretoria';
const OTHERS = 'Os demais vão para Compras';

// O caso D-01, rodada 3, como `TestConversations` o responde.
const D01: readonly Proposed[] = [
  [step('n1', 'start', 'Início')],
  [step('n2', 'human-task', 'Informar pedido'), INFORMS],
  [link('n1', 'out', 'n2')],
  [
    {
      type: 'addField',
      id: 'f1',
      nodeId: 'n2',
      label: 'Valor',
      fieldType: 'number',
      key: 'valor',
      required: true,
    },
    INFORMS,
  ],
  [
    {
      type: 'addField',
      id: 'f2',
      nodeId: 'n2',
      label: 'Urgente',
      fieldType: 'checkbox',
      key: 'urgente',
    },
    URGENCY,
  ],
  [
    {
      type: 'addField',
      id: 'f3',
      nodeId: 'n2',
      label: 'Justificativa',
      fieldType: 'long-text',
      key: 'justificativa',
    },
    URGENCY,
  ],
  [
    {
      type: 'setFieldRule',
      nodeId: 'n2',
      fieldId: 'f3',
      required: true,
      dataKey: 'urgente',
      operator: '==',
      value: 'true',
    },
    URGENCY,
  ],
  [step('n3', 'decision', 'Valor alto?'), HIGH],
  [{ type: 'addBranch', id: 'b1', nodeId: 'n3', label: 'Valor alto' }, HIGH],
  [{ type: 'addBranch', id: 'b2', nodeId: 'n3', label: 'Demais' }, OTHERS],
  [step('n4', 'approval', 'Aprovação Diretoria'), HIGH],
  [step('n5', 'merge', 'Convergência')],
  [step('n6', 'human-task', 'Compras'), OTHERS],
  [step('n7', 'end', 'Fim')],
  [step('n8', 'end', 'Fim de recusa')],
  [link('n2', 'out', 'n3')],
  [link('n3', 'b1', 'n4')],
  [link('n3', 'b2', 'n5')],
  [link('n4', 'approved', 'n5')],
  [link('n4', 'rejected', 'n8')],
  [link('n5', 'out', 'n6')],
  [link('n6', 'out', 'n7')],
  [
    {
      type: 'setBranchComparison',
      nodeId: 'n3',
      branchId: 'b1',
      dataNodeId: 'n2',
      dataKey: 'valor',
      operator: '>',
      value: '1000',
    },
  ],
  [{ type: 'setDefaultBranch', nodeId: 'n3', branchId: 'b2' }],
  [owner('n2', 'o solicitante')],
  [owner('n4', 'Diretoria')],
  [owner('n6', 'Compras')],
];

const LABELS = [
  'Início',
  'Informar pedido',
  'Valor alto?',
  'Aprovação Diretoria',
  'Convergência',
  'Compras',
  'Fim',
  'Fim de recusa',
];

const EMPTY: ProcessDocument = {
  version: 2,
  lanes: [],
  graph: { nodes: [], edges: [] },
};

function sequentialIds() {
  let next = 0;
  return vi.fn(() => {
    next += 1;
    return `id-${next}`;
  });
}

function build(overrides: Partial<MaterializeParams> = {}) {
  return materialize({
    document: EMPTY,
    parts: partsOf(D01),
    levelPath: [],
    createId: sequentialIds(),
    ...overrides,
  });
}

function named(document: ProcessDocument, label: string): GraphNode {
  const found = document.graph.nodes.find((node) => node.data.label === label);
  if (found === undefined) {
    throw new Error(`bloco ausente: ${label}`);
  }
  return found;
}

function labelsOf(document: ProcessDocument) {
  return document.graph.nodes.map((node) => node.data.label);
}

function connectionsOf(document: ProcessDocument) {
  const labels = new Map(
    document.graph.nodes.map((node) => [node.id, node.data.label]),
  );
  const branches = new Map(
    document.graph.nodes
      .flatMap((node) => node.data.branches ?? [])
      .map((branch) => [branch.id, branch.label]),
  );
  return document.graph.edges.map((edge) => {
    const port = branches.get(edge.sourceHandle ?? '') ?? edge.sourceHandle;
    return `${labels.get(edge.source)}.${port}>${labels.get(edge.target)}`;
  });
}

describe('materialize: caso D-01', () => {
  it('sem partes, devolve o mesmo documento', () => {
    const result = build({ parts: [] });

    expect(result.document).toBe(EMPTY);
  });

  it('cria os blocos com os tipos e os nomes da proposta', () => {
    const { document } = build();

    expect(labelsOf(document)).toEqual(LABELS);
    expect(document.graph.nodes.map(kindOf)).toEqual([
      'start',
      'human-task',
      'decision',
      'approval',
      'merge',
      'human-task',
      'end',
      'end',
    ]);
  });

  it('liga os blocos por portas que o editor conhece', () => {
    const { document } = build();

    expect(connectionsOf(document)).toEqual([
      'Início.out>Informar pedido',
      'Informar pedido.out>Valor alto?',
      'Valor alto?.Valor alto>Aprovação Diretoria',
      'Valor alto?.Demais>Convergência',
      'Aprovação Diretoria.approved>Convergência',
      'Aprovação Diretoria.rejected>Fim de recusa',
      'Convergência.out>Compras',
      'Compras.out>Fim',
    ]);
    for (const edge of document.graph.edges) {
      const source = document.graph.nodes.find(
        (node) => node.id === edge.source,
      ) as GraphNode;
      expect(outputPorts(source).map((port) => port.id)).toContain(
        edge.sourceHandle,
      );
      expect(edge.targetHandle).toBe('in');
    }
  });

  it('cria o formulário na tarefa, com a regra de exibição', () => {
    const { document } = build();

    const fields = named(document, 'Informar pedido').data.fields ?? [];

    expect(fields).toMatchObject([
      { label: 'Valor', type: 'number', required: true, key: 'valor' },
      { label: 'Urgente', type: 'checkbox', required: false, key: 'urgente' },
      {
        label: 'Justificativa',
        type: 'long-text',
        required: true,
        key: 'justificativa',
        visibleWhen: writeFieldRule({
          kind: 'compare',
          name: 'urgente',
          operator: '==',
          value: true,
        }),
      },
    ]);
  });

  it('faz a decisão automática, com a condição e o ramo padrão', () => {
    const { document } = build();

    const decision = named(document, 'Valor alto?');
    const task = named(document, 'Informar pedido');
    const [high, others] = decision.data.branches ?? [];

    expect(decision.data.automatic).toBe(true);
    expect(decision.data.branches?.map((branch) => branch.label)).toEqual([
      'Valor alto',
      'Demais',
    ]);
    expect(high?.condition).toBe(
      writeCondition({
        stepKey: stepKeys(document.graph).get(task.id) as string,
        dataKey: 'valor',
        operator: '>',
        value: 1000,
      }),
    );
    expect(others?.condition).toBeUndefined();
    expect(decision.data.defaultBranchId).toBe(others?.id);
  });
});

describe('materialize: responsável', () => {
  it('deixa o pendente com a lista vazia, sem o vínculo', () => {
    const { document, pending } = build();

    for (const label of ['Informar pedido', 'Aprovação Diretoria', 'Compras']) {
      expect(named(document, label).data.candidates).toEqual([]);
      expect(named(document, label).data.assignee).toBeUndefined();
    }
    expect(pending).toEqual([
      {
        kind: 'assignee',
        ref: { nodeId: 'n2' },
        text: 'o solicitante',
      },
      { kind: 'assignee', ref: { nodeId: 'n4' }, text: 'Diretoria' },
      { kind: 'assignee', ref: { nodeId: 'n6' }, text: 'Compras' },
    ]);
  });

  it.each(['human-task', 'approval'])(
    'deixa %s nova sem setAssignee pendente e sem ninguém',
    (kind) => {
      const { document, pending } = build({
        parts: partsOf([[step('x', kind, 'Conferir')]]),
      });

      expect(named(document, 'Conferir').data.candidates).toEqual([]);
      expect(pending).toEqual([
        { kind: 'assignee', ref: { nodeId: 'x' }, text: '' },
      ]);
    },
  );

  it('grava os candidatos escolhidos e tira a pendência', () => {
    const candidates = [{ kind: 'role', id: 'r-1' }] as const;

    const { document, pending } = build({
      assignees: new Map([
        [itemKey({ nodeId: 'n4' }), { kind: 'candidates', candidates }],
        [itemKey({ nodeId: 'n6' }), { kind: 'anyMember' }],
      ]),
    });

    const board = named(document, 'Aprovação Diretoria');
    expect(board.data.candidates).toEqual(candidates);
    expect(board.data.assignee).toBeUndefined();
    expect(named(document, 'Compras').data).not.toHaveProperty('candidates');
    expect(pending).toEqual([
      { kind: 'assignee', ref: { nodeId: 'n2' }, text: 'o solicitante' },
    ]);
  });
});

// O `process` confere, com o validador de verdade, que este desenho não tem
// problema nenhum: `DescribedProcessValidationTest`.
describe('materialize: o desenho aplicado', () => {
  it('com os responsáveis escolhidos, é o que o process aceita', () => {
    const { document, pending } = build({
      assignees: new Map([
        [itemKey({ nodeId: 'n2' }), { kind: 'anyMember' }],
        [
          itemKey({ nodeId: 'n4' }),
          { kind: 'candidates', candidates: [{ kind: 'role', id: 'r-1' }] },
        ],
        [
          itemKey({ nodeId: 'n6' }),
          { kind: 'candidates', candidates: [{ kind: 'role', id: 'r-2' }] },
        ],
      ]),
    });

    expect(pending).toEqual([]);
    expect(JSON.parse(serializeDocument(document))).toEqual(described);
  });
});

describe('a lista vazia de candidatos', () => {
  it('sobrevive a gravar e reabrir', () => {
    const task: GraphNode = {
      id: 'a',
      type: 'human-task',
      position: { x: 0, y: 0 },
      data: { label: 'Tarefa', candidates: [] },
    };
    const document = { ...EMPTY, graph: { nodes: [task], edges: [] } };

    const reopened = parseDocument(serializeDocument(document));

    expect(reopened?.document.graph.nodes[0]?.data.candidates).toEqual([]);
  });
});

describe('materialize: origem', () => {
  it('devolve o trecho de cada bloco, ramo e campo criado', () => {
    const { document, origins } = build();

    const byLabel = new Map(origins.map((origin) => [origin.label, origin]));

    expect(origins).toHaveLength(LABELS.length + 2 + 3);
    expect(byLabel.get('Informar pedido')).toMatchObject({
      ref: { nodeId: 'n2' },
      id: named(document, 'Informar pedido').id,
      kind: 'human-task',
      sourceExcerpt: INFORMS,
    });
    expect(byLabel.get('Valor')).toMatchObject({
      ref: { nodeId: 'n2', fieldId: 'f1' },
      kind: 'number',
      sourceExcerpt: INFORMS,
    });
    expect(byLabel.get('Demais')).toMatchObject({
      ref: { nodeId: 'n3', branchId: 'b2' },
      kind: 'branch',
      sourceExcerpt: OTHERS,
    });
    expect(byLabel.get('Convergência')?.sourceExcerpt).toBe('');
  });

  it('a revisão troca o item e mantém identificador e posição', () => {
    const first = build();
    const revision: SuggestionPart = {
      ...(partsOf([
        [step('n6', 'human-task', 'Comprar o item'), OTHERS],
      ])[0] as SuggestionPart),
      seq: D01.length + 1,
      kind: 'revision',
      replaces: 13,
    };

    const revised = build({
      parts: [...partsOf(D01), revision],
      identities: first.identities,
      positions: first.positions,
    });

    const before = named(first.document, 'Compras');
    const after = named(revised.document, 'Comprar o item');
    expect(after.id).toBe(before.id);
    expect(after.position).toEqual(before.position);
    expect(labelsOf(revised.document)).toHaveLength(LABELS.length);
  });
});

describe('materialize: posição e estabilidade', () => {
  it('nenhum bloco muda de lugar nem de identificador depois de aparecer', () => {
    const createId = sequentialIds();
    const parts = partsOf(D01);
    const seen = new Map<string, { id: string; position: unknown }>();
    let previous = build({ parts: [], createId });

    for (let count = 1; count <= parts.length; count += 1) {
      previous = build({
        parts: parts.slice(0, count),
        createId,
        identities: previous.identities,
        positions: previous.positions,
      });
      for (const node of previous.document.graph.nodes) {
        const first = seen.get(node.data.label) ?? {
          id: node.id,
          position: node.position,
        };
        seen.set(node.data.label, first);
        expect({ id: node.id, position: node.position }).toEqual(first);
      }
    }

    expect([...seen.keys()]).toEqual(LABELS);
  });

  it('empilha os blocos novos sem sobrepor e anota a posição de cada um', () => {
    const { document, positions } = build();

    const rows = document.graph.nodes.map((node) => node.position.y);

    expect(new Set(rows).size).toBe(LABELS.length);
    for (const node of document.graph.nodes) {
      expect(positions.get(node.id)).toEqual(node.position);
    }
  });

  it('o aplicar monta o mesmo que a prévia, sem pedir identificador novo', () => {
    const preview = build();
    const createId = sequentialIds();

    const applied = build({
      createId,
      identities: preview.identities,
      positions: preview.positions,
    });

    expect(applied.document).toEqual(preview.document);
    expect(createId).not.toHaveBeenCalled();
  });
});

describe('materialize: aceite em parte', () => {
  it.each<[string, { nodeId: string; fieldId?: string }, string]>([
    ['a Diretoria', { nodeId: 'n4' }, 'Aprovação Diretoria'],
    ['a Convergência', { nodeId: 'n5' }, 'Convergência'],
  ])('recompõe o conjunto sem %s', (_title, excluded, gone) => {
    const { document, pending, origins } = build({ excluded: [excluded] });

    const ids = new Set(document.graph.nodes.map((node) => node.id));
    expect(labelsOf(document)).toEqual(
      LABELS.filter((label) => label !== gone),
    );
    for (const edge of document.graph.edges) {
      expect(ids.has(edge.source) && ids.has(edge.target)).toBe(true);
    }
    expect(origins.map((origin) => origin.label)).not.toContain(gone);
    expect(pending.map((item) => item.ref.nodeId)).not.toContain(
      excluded.nodeId,
    );
  });

  it('sem o campo Valor, o ramo fica sem condição e vira pendência', () => {
    const { document, pending } = build({
      excluded: [{ nodeId: 'n2', fieldId: 'f1' }],
    });

    const task = named(document, 'Informar pedido');
    const [high] = named(document, 'Valor alto?').data.branches ?? [];

    expect(task.data.fields?.map((field) => field.label)).toEqual([
      'Urgente',
      'Justificativa',
    ]);
    expect(high?.condition).toBeUndefined();
    expect(pending).toContainEqual({
      kind: 'condition',
      ref: { nodeId: 'n3', branchId: 'b1' },
    });
  });
});

const EXISTING: GraphNode = {
  id: 'old-1',
  type: 'human-task',
  position: { x: 640, y: 320 },
  data: { label: 'Antiga', candidates: [{ kind: 'role', id: 'r-9' }] },
};

describe('materialize: o que já existia', () => {
  it('não move nem mexe no responsável do bloco existente', () => {
    const { document } = build({
      document: { ...EMPTY, graph: { nodes: [EXISTING], edges: [] } },
      parts: partsOf([
        [step('x', 'end', 'Encerrar')],
        [owner('old-1', 'Diretoria')],
      ]),
    });

    expect(document.graph.nodes[0]).toEqual(EXISTING);
    expect(named(document, 'Encerrar').position.y).toBeGreaterThan(
      EXISTING.position.y,
    );
  });

  it('não muda o modo de uma decisão existente', () => {
    const decision: GraphNode = {
      id: 'old-2',
      type: 'decision',
      position: { x: 0, y: 0 },
      data: {
        label: 'Escolher',
        branches: [{ id: 'old-b', label: 'Sim' }],
      },
    };

    const { document } = build({
      document: { ...EMPTY, graph: { nodes: [decision], edges: [] } },
      parts: partsOf([
        [{ type: 'setDefaultBranch', nodeId: 'old-2', branchId: 'old-b' }],
      ]),
    });

    expect(named(document, 'Escolher').data.automatic).toBeUndefined();
  });

  it('monta no subprocesso do pedido e deixa a raiz como estava', () => {
    const subprocess: GraphNode = {
      id: 'sub',
      type: 'subprocess',
      position: { x: 0, y: 0 },
      data: { label: 'Compra', process: { nodes: [], edges: [] } },
    };

    const { document } = build({
      document: { ...EMPTY, graph: { nodes: [subprocess], edges: [] } },
      parts: partsOf([[step('x', 'end', 'Encerrar')]]),
      levelPath: ['sub'],
    });

    expect(labelsOf(document)).toEqual(['Compra']);
    expect(
      document.graph.nodes[0]?.data.process?.nodes.map(
        (node) => node.data.label,
      ),
    ).toEqual(['Encerrar']);
  });
});
