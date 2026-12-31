import type {
  SuggestionOperation,
  SuggestionPart,
} from '@/shared/api/assistance-contract';
import { materialize } from '../../description/model/materialize';
import type { GraphNode } from '../../model/blocks';
import { type ActivityResult, stepKeys } from '../../model/data-catalog';
import type { Declarations } from '../../model/declarations';
import { EVENT_DECLARATIONS } from '../../model/declarations-test-kit';
import type { ProcessDocument } from '../../model/document';
import { block } from '../../model/test-graph';
import { applyRule } from './apply-rule';
import { proposedRule } from './proposed-rule';

const activityResult: ActivityResult = ({ activityType }) =>
  activityType === 'http.request.v1'
    ? [
        { key: 'saldo', label: 'Saldo', type: 'number' },
        { key: 'ativo', label: 'Ativo', type: 'checkbox' },
        { key: 'situacao', label: 'Situação', type: 'text' },
      ]
    : [];

const SOURCES: readonly GraphNode[] = [
  block({
    id: 'consulta',
    type: 'automated-task',
    data: { label: 'Consulta', activityType: 'http.request.v1' },
  }),
  block({
    id: 'analise',
    type: 'subprocess',
    data: {
      label: 'Análise',
      dataOutputs: [{ id: 'o-1', key: 'total', expression: '1 + 1' }],
    },
  }),
  block({
    id: 'espera',
    type: 'wait-event',
    data: {
      label: 'Aguardar pagamento',
      eventDefinitionRefs: ['r-pago'],
      eventOutputs: [{ definitionId: 'r-pago', key: 'pago' }],
    },
  }),
  block({
    id: 'receber',
    type: 'receive-task',
    data: {
      label: 'Receber pedido',
      messageRef: 'm-pedido',
      outputKey: 'recebido',
    },
  }),
];

const BRANCH_IDS = ['baixo', 'alto', 'normal'];

function decision(): GraphNode {
  const branches = BRANCH_IDS.map((id) => ({ id, label: id }));
  return block({
    id: 'alcada',
    type: 'decision',
    data: { label: 'Alçada', branches, defaultBranchId: 'normal' },
  });
}

function documentOf(declarations?: Declarations): ProcessDocument {
  return {
    version: 2,
    lanes: [],
    graph: { nodes: [...SOURCES, decision()], edges: [] },
    ...(declarations === undefined ? {} : { declarations }),
  };
}

interface Compared {
  readonly dataNodeId: string;
  readonly dataKey: string;
  readonly operator: string;
  readonly value: string;
}

function comparison(compared: Compared): SuggestionOperation {
  return {
    type: 'setBranchComparison',
    id: '',
    nodeId: 'alcada',
    port: '',
    targetId: '',
    edgeId: '',
    branchId: 'alto',
    fieldId: '',
    kind: '',
    label: '',
    source: '',
    fieldType: '',
    key: '',
    required: false,
    options: [],
    assignee: '',
    ...compared,
  };
}

function partOf(operation: SuggestionOperation): SuggestionPart {
  return {
    seq: 1,
    kind: 'operation',
    understanding: 'Acima do limite',
    sourceExcerpt: 'acima de mil',
    replaces: 0,
    reason: '',
    explained: false,
    content: { operations: [operation], openQuestions: [] },
  };
}

interface Writing {
  readonly document: ProcessDocument;
  readonly operation: SuggestionOperation;
  readonly declarations?: Declarations;
}

function byDescription({ operation, ...context }: Writing): ProcessDocument {
  return materialize({
    ...context,
    activityResult,
    parts: [partOf(operation)],
    levelPath: [],
    createId: () => 'novo',
  }).document;
}

function byAdjustment(writing: Writing): ProcessDocument {
  return applyRule({ ...writing, activityResult, levelPath: [] });
}

function branchesOf(document: ProcessDocument) {
  const node = document.graph.nodes.find((item) => item.id === 'alcada');
  return node?.data.branches ?? [];
}

function conditionOf(document: ProcessDocument) {
  return branchesOf(document).find((branch) => branch.id === 'alto')?.condition;
}

const NUMBER_RESULT: Compared = {
  dataNodeId: 'consulta',
  dataKey: 'saldo',
  operator: '>',
  value: '1000',
};

const FORM_AND_ACTIVITY: readonly [string, Compared, string][] = [
  [
    'resultado numérico de atividade',
    NUMBER_RESULT,
    'etapas.consulta.saldo > 1000',
  ],
  [
    'resultado booleano de atividade',
    {
      dataNodeId: 'consulta',
      dataKey: 'ativo',
      operator: '==',
      value: 'true',
    },
    'etapas.consulta.ativo == true',
  ],
  [
    'resultado textual de atividade',
    {
      dataNodeId: 'consulta',
      dataKey: 'situacao',
      operator: '==',
      value: '1000',
    },
    'etapas.consulta.situacao == "1000"',
  ],
  [
    'saída calculada de subprocesso com número',
    { dataNodeId: 'analise', dataKey: 'total', operator: '>', value: '1000' },
    'etapas.analise.total > 1000',
  ],
  [
    'saída calculada de subprocesso com booleano',
    { dataNodeId: 'analise', dataKey: 'total', operator: '==', value: 'false' },
    'etapas.analise.total == false',
  ],
  [
    'saída calculada de subprocesso com texto',
    {
      dataNodeId: 'analise',
      dataKey: 'total',
      operator: '==',
      value: 'aberto',
    },
    'etapas.analise.total == "aberto"',
  ],
];

const EVENTS_AND_MESSAGES: readonly [string, Compared, string][] = [
  [
    'número capturado por evento',
    { dataNodeId: 'espera', dataKey: 'valor', operator: '>', value: '1000' },
    'etapas.pago.valor > 1000',
  ],
  [
    'texto capturado por evento',
    { dataNodeId: 'espera', dataKey: 'motivo', operator: '==', value: '10' },
    'etapas.pago.motivo == "10"',
  ],
  [
    'número da mensagem recebida',
    { dataNodeId: 'receber', dataKey: 'valor', operator: '<', value: '5' },
    'etapas.recebido.valor < 5',
  ],
  [
    'booleano da mensagem recebida',
    {
      dataNodeId: 'receber',
      dataKey: 'urgente',
      operator: '==',
      value: 'true',
    },
    'etapas.recebido.urgente == true',
  ],
];

describe.each([
  ['na descrição', byDescription],
  ['no ajuste', byAdjustment],
])('tipo do dado que não é campo de formulário, %s', (_, write) => {
  it.each(FORM_AND_ACTIVITY)('escreve %s', (__, compared, expected) => {
    const operation = comparison(compared);

    const after = write({ document: documentOf(), operation });

    expect(conditionOf(after)).toBe(expected);
  });

  it.each(EVENTS_AND_MESSAGES)(
    'escreve o %s com as declarações do documento',
    (__, compared, expected) => {
      const operation = comparison(compared);
      const document = documentOf(EVENT_DECLARATIONS);

      const after = write({ document, operation });

      expect(conditionOf(after)).toBe(expected);
    },
  );

  it.each(EVENTS_AND_MESSAGES)(
    'escreve o %s com as declarações recebidas',
    (__, compared, expected) => {
      const operation = comparison(compared);
      const declarations = EVENT_DECLARATIONS;

      const after = write({ document: documentOf(), operation, declarations });

      expect(conditionOf(after)).toBe(expected);
    },
  );

  it('mantém a ordem dos ramos', () => {
    const operation = comparison(NUMBER_RESULT);

    const after = write({ document: documentOf(), operation });

    expect(branchesOf(after).map(({ id }) => id)).toEqual(BRANCH_IDS);
  });
});

describe('applyRule: referência depois de renomear', () => {
  it('mantém a chave do bloco de atividade renomeado', () => {
    const operation = comparison(NUMBER_RESULT);
    const after = byAdjustment({ document: documentOf(), operation });

    const renamed = after.graph.nodes.map((node) =>
      node.id === 'consulta'
        ? { ...node, data: { ...node.data, label: 'Outro nome' } }
        : node,
    );

    const keys = stepKeys({ nodes: renamed, edges: [] });
    expect(keys.get('consulta')).toBe('consulta');
    expect(conditionOf(after)).toContain('etapas.consulta.saldo');
  });
});

describe('proposedRule: número de dado que não é campo', () => {
  it.each<[string, Compared]>([
    ['resultado de atividade', NUMBER_RESULT],
    [
      'dado capturado por evento',
      { dataNodeId: 'espera', dataKey: 'valor', operator: '>', value: '1000' },
    ],
  ])('mostra o número interpretado de %s', (_, compared) => {
    const proposed = proposedRule({
      document: documentOf(EVENT_DECLARATIONS),
      levelPath: [],
      target: { kind: 'branch', nodeId: 'alcada', branchId: 'alto' },
      parts: [partOf(comparison(compared))],
      activityResult,
    });

    expect(proposed?.interpreted).toEqual({
      value: '1.000',
      sourceExcerpt: 'acima de mil',
    });
  });
});
