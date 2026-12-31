import type {
  SuggestionOperation,
  SuggestionPart,
  UnguaranteedData,
} from '@/shared/api/assistance-contract';
import { suggestionFailureMessage } from '@/shared/api/assistance-errors';
import { fieldKeys } from '@/shared/process/field-keys';
import type { BlockData, GraphNode } from '../../model/blocks';
import type { ProcessDocument } from '../../model/document';
import { block, link } from '../../model/test-graph';
import { applyRule } from './apply-rule';
import { currentRule } from './current-rule';
import { proposedRule } from './proposed-rule';
import { type RuleTarget, ruleRequest } from './rule-target';
import { ruleFailureMessage } from './rule-texts';

const BRANCH: RuleTarget = {
  kind: 'branch',
  nodeId: 'alcada',
  branchId: 'alto',
};
const DEFAULT_BRANCH: RuleTarget = { ...BRANCH, branchId: 'normal' };
const FIELD: RuleTarget = {
  kind: 'field',
  nodeId: 'pedir',
  fieldId: 'f-obs',
};
const DEADLINE: RuleTarget = { kind: 'deadline', nodeId: 'pedir' };

const FIELDS = [
  { id: 'f-valor', label: 'Valor', type: 'number', required: false },
  { id: 'f-nome', label: 'Nome', type: 'text', required: false },
  { id: 'f-obs', label: 'Observação', type: 'text', required: false },
] as const;

interface Written {
  readonly condition?: string;
  readonly visibleWhen?: string;
  readonly request?: Partial<BlockData>;
  readonly decision?: Partial<BlockData>;
}

function nodes({
  condition,
  visibleWhen,
  request,
  decision,
}: Written = {}): GraphNode[] {
  const fields = FIELDS.map((field) =>
    field.id === 'f-obs' && visibleWhen !== undefined
      ? { ...field, visibleWhen }
      : field,
  ) as BlockData['fields'];
  const branches = [
    {
      id: 'alto',
      label: 'Alto',
      ...(condition === undefined ? {} : { condition }),
    },
    { id: 'normal', label: 'Normal' },
  ];
  return [
    block({ id: 'inicio', type: 'start' }),
    block({
      id: 'pedir',
      type: 'human-task',
      data: { label: 'Pedido', fields, ...request },
    }),
    block({
      id: 'alcada',
      type: 'decision',
      data: {
        label: 'Alçada',
        branches,
        defaultBranchId: 'normal',
        ...decision,
      },
    }),
    block({ id: 'fim', type: 'end' }),
  ];
}

function documentOf(written: Written = {}): ProcessDocument {
  return {
    version: 2,
    lanes: [],
    graph: {
      nodes: nodes(written),
      edges: [
        link({ source: 'inicio', target: 'pedir' }),
        link({ source: 'pedir', target: 'alcada' }),
        link({ source: 'alcada', target: 'fim', sourceHandle: 'alto' }),
        link({ source: 'alcada', target: 'fim', sourceHandle: 'normal' }),
      ],
    },
  };
}

function operation(
  values: Partial<SuggestionOperation> & Pick<SuggestionOperation, 'type'>,
): SuggestionOperation {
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

function comparison(values: Partial<SuggestionOperation> = {}) {
  return operation({
    type: 'setBranchComparison',
    nodeId: 'alcada',
    branchId: 'alto',
    dataNodeId: 'pedir',
    dataKey: 'valor',
    operator: '>',
    value: '1000',
    ...values,
  });
}

function fieldRule(values: Partial<SuggestionOperation> = {}) {
  return operation({
    type: 'setFieldRule',
    nodeId: 'pedir',
    fieldId: 'f-obs',
    dataNodeId: 'pedir',
    dataKey: 'valor',
    operator: '>',
    value: '10',
    required: true,
    ...values,
  });
}

function deadline(value: string) {
  return operation({ type: 'setDeadline', nodeId: 'pedir', value });
}

function apply(document: ProcessDocument, proposed: SuggestionOperation) {
  return applyRule({ document, levelPath: [], operation: proposed });
}

function dataOf(document: ProcessDocument, id: string) {
  return document.graph.nodes.find((node) => node.id === id)?.data;
}

function conditionOf(document: ProcessDocument) {
  return dataOf(document, 'alcada')?.branches?.[0]?.condition;
}

describe('ruleRequest', () => {
  it.each([
    [BRANCH, 'editBranch', { nodeId: 'alcada', branchId: 'alto' }],
    [FIELD, 'editField', { nodeId: 'pedir', fieldId: 'f-obs' }],
    [DEADLINE, 'editDeadline', { nodeId: 'pedir' }],
  ])('asks about $kind with its own selection', (target, intent, selection) => {
    expect(ruleRequest(target)).toStrictEqual({ intent, selection });
  });
});

describe('currentRule', () => {
  const read = (target: RuleTarget, written: Written = {}) =>
    currentRule({ document: documentOf(written), levelPath: [], target });

  it.each(['etapas.pedido.valor > 1000', 'has(etapas.pedido.nome)'])(
    'offers to edit the branch condition %s',
    (condition) => {
      expect(read(BRANCH, { condition })).toEqual({
        kind: 'editable',
        text: condition,
      });
    },
  );

  it('offers a branch without condition with empty text', () => {
    expect(read(BRANCH)).toEqual({ kind: 'editable', text: '' });
  });

  it('keeps a hand written branch condition as advanced', () => {
    const condition =
      'etapas.pedido.valor > 1000 && etapas.pedido.valor < 5000';

    expect(read(BRANCH, { condition })).toEqual({
      kind: 'advanced',
      text: condition,
    });
  });

  it('keeps a hand written field rule as advanced', () => {
    const visibleWhen = 'formulario.valor + formulario.valor > 10';

    expect(read(FIELD, { visibleWhen })).toEqual({
      kind: 'advanced',
      text: visibleWhen,
    });
  });

  it('offers to edit a simple field rule', () => {
    const visibleWhen = 'formulario.valor > 10';

    expect(read(FIELD, { visibleWhen })).toEqual({
      kind: 'editable',
      text: visibleWhen,
    });
  });

  it('writes the current deadline in Portuguese', () => {
    const request = { dueIn: { amount: 2, unit: 'days' as const } };

    expect(read(DEADLINE, { request })).toEqual({
      kind: 'editable',
      text: '2 dias',
    });
  });

  it('flags the default branch', () => {
    expect(read(DEFAULT_BRANCH)).toEqual({ kind: 'default-branch' });
  });

  it.each<[string, RuleTarget]>([
    ['branch', { ...BRANCH, branchId: 'outro' }],
    ['field', { ...FIELD, fieldId: 'outro' }],
    ['block', { ...DEADLINE, nodeId: 'outro' }],
  ])('returns nothing for a missing %s', (_, target) => {
    expect(read(target)).toBeUndefined();
  });
});

function timedBlock(type: string, data: Partial<BlockData> = {}) {
  const only = block({ id: 'pedir', type, data });
  const document: ProcessDocument = {
    version: 2,
    lanes: [],
    graph: { nodes: [only], edges: [] },
  };
  return document;
}

const TWO_DAYS = { amount: 2, unit: 'days' } as const;

describe.each([
  ['human-task', 'dueIn'],
  ['approval', 'dueIn'],
  ['wait-event', 'deadline'],
] as const)('deadline of a %s', (type, property) => {
  it('is read from the block', () => {
    const document = timedBlock(type, { [property]: TWO_DAYS });

    expect(currentRule({ document, levelPath: [], target: DEADLINE })).toEqual({
      kind: 'editable',
      text: '2 dias',
    });
  });

  it('is written on the block', () => {
    const after = apply(timedBlock(type), deadline('2 days'));

    expect(dataOf(after, 'pedir')?.[property]).toEqual(TWO_DAYS);
  });
});

describe('applyRule', () => {
  it('changes only the operator symbol of the same data and value', () => {
    const before = documentOf({ condition: 'etapas.pedido.valor>1000' });

    const after = apply(before, comparison({ operator: '>=' }));

    expect(after).toEqual(
      documentOf({ condition: 'etapas.pedido.valor>=1000' }),
    );
  });

  it('keeps the other branch rule and the field visibility rule when swapping the operator', () => {
    const ruled = (operator: string) =>
      documentOf({
        visibleWhen: 'formulario.valor > 500',
        decision: {
          branches: [
            {
              id: 'alto',
              label: 'Alto',
              condition: `etapas.pedido.valor${operator}1000`,
            },
            {
              id: 'medio',
              label: 'Médio',
              condition: 'etapas.pedido.valor > 100',
            },
            { id: 'normal', label: 'Normal' },
          ],
        },
      });

    const after = apply(ruled('>'), comparison({ operator: '>=' }));

    expect(after).toEqual(ruled('>='));
  });

  it('writes a new condition and pins the cited keys in one document', () => {
    const before = documentOf();

    const after = apply(before, comparison());

    expect(conditionOf(after)).toBe('etapas.pedido.valor > 1000');
    expect(dataOf(after, 'pedir')?.key).toBe('pedido');
    expect(dataOf(after, 'pedir')?.fields?.[0]?.key).toBe('valor');
    expect(before).toEqual(documentOf());
  });

  it('rewrites the condition when the value changes', () => {
    const before = documentOf({ condition: 'etapas.pedido.valor > 1000' });

    const after = apply(before, comparison({ value: '5000' }));

    expect(conditionOf(after)).toBe('etapas.pedido.valor > 5000');
  });

  it('keeps the branch order, default branch and decision mode', () => {
    const after = apply(documentOf(), comparison());

    const decision = dataOf(after, 'alcada');
    expect(decision?.branches?.map(({ id }) => id)).toEqual(['alto', 'normal']);
    expect(decision?.defaultBranchId).toBe('normal');
    expect(decision?.automatic).toBeUndefined();
  });

  it('writes the field rule, the obligation and the cited key', () => {
    const after = apply(documentOf(), fieldRule());

    const fields = dataOf(after, 'pedir')?.fields;
    expect(fields?.[2]).toMatchObject({
      visibleWhen: 'formulario.valor > 10',
      required: true,
    });
    expect(fields?.[0]?.key).toBe('valor');
  });

  it('writes the deadline of the block', () => {
    const after = apply(documentOf(), deadline('2 days'));

    expect(dataOf(after, 'pedir')?.dueIn).toEqual({ amount: 2, unit: 'days' });
  });

  it('writes only the obligation and keeps the rule without a comparison', () => {
    const visibleWhen = 'formulario.valor > 500';
    const onlyRequired = fieldRule({ dataKey: '', operator: '', value: '' });

    const after = apply(documentOf({ visibleWhen }), onlyRequired);

    expect(dataOf(after, 'pedir')?.fields?.[2]).toMatchObject({
      visibleWhen,
      required: true,
    });
  });

  it('keeps the reference after the cited field is renamed', () => {
    const after = apply(documentOf(), comparison());
    const data = dataOf(after, 'pedir');
    const fields = data?.fields?.map((field) =>
      field.id === 'f-valor' ? { ...field, label: 'Total' } : field,
    );

    const keys = fieldKeys(fields ?? []);

    expect(keys.get('f-valor')).toBe('valor');
    expect(conditionOf(after)).toBe('etapas.pedido.valor > 1000');
  });

  it('applies inside the subprocess of the level path', () => {
    const inner = documentOf().graph;
    const document: ProcessDocument = {
      version: 2,
      lanes: [],
      graph: {
        nodes: [
          block({ id: 'sub', type: 'subprocess', data: { process: inner } }),
        ],
        edges: [],
      },
    };

    const after = applyRule({
      document,
      levelPath: ['sub'],
      operation: deadline('2 days'),
    });

    const changed = after.graph.nodes[0]?.data.process?.nodes[1]?.data.dueIn;
    expect(changed).toEqual({ amount: 2, unit: 'days' });
  });

  it.each<[string, Written, SuggestionOperation]>([
    ['condition', { condition: 'etapas.pedido.valor > 1000' }, comparison()],
    [
      'deadline',
      { request: { dueIn: { amount: 2, unit: 'days' } } },
      deadline('2 days'),
    ],
  ])('returns the same document when the %s is unchanged', (_, written, op) => {
    const document = documentOf(written);

    expect(apply(document, op)).toBe(document);
  });
});

function partOf(
  proposed: SuggestionOperation,
  values: Partial<SuggestionPart> = {},
): SuggestionPart {
  return {
    seq: 1,
    kind: 'operation',
    understanding: 'Acima de mil, passa pela diretoria',
    sourceExcerpt: 'acima de mil',
    replaces: 0,
    reason: '',
    explained: false,
    content: { operations: [proposed], openQuestions: [] },
    ...values,
  };
}

interface Proposing {
  readonly written?: Written;
  readonly target?: RuleTarget;
  readonly unguaranteedData?: readonly UnguaranteedData[];
}

function propose(
  parts: readonly SuggestionPart[],
  { written, target = BRANCH, unguaranteedData }: Proposing = {},
) {
  return proposedRule({
    document: documentOf(written),
    levelPath: [],
    target,
    parts,
    ...(unguaranteedData === undefined ? {} : { unguaranteedData }),
  });
}

describe('proposedRule', () => {
  it('shows the sentence, the rule before and after and the document', () => {
    const written = { condition: 'etapas.pedido.valor > 500' };

    const proposed = propose([partOf(comparison())], { written });

    expect(proposed).toMatchObject({
      understanding: 'Acima de mil, passa pela diretoria',
      before: 'etapas.pedido.valor > 500',
      after: 'etapas.pedido.valor > 1000',
    });
    expect(proposed?.document).toEqual(
      apply(documentOf(written), comparison()),
    );
  });

  it('shows the interpreted number next to what the person wrote', () => {
    expect(propose([partOf(comparison())])?.interpreted).toEqual({
      value: '1.000',
      sourceExcerpt: 'acima de mil',
    });
  });

  it('has no interpreted value for text data', () => {
    const text = comparison({
      dataKey: 'nome',
      operator: '==',
      value: 'Ana',
    });

    const proposed = propose([partOf(text)]);

    expect(proposed?.after).toBe('etapas.pedido.nome == "Ana"');
    expect(proposed?.interpreted).toBeUndefined();
  });

  it('uses the revision of a part', () => {
    const revised = partOf(comparison({ value: '2000' }), {
      seq: 2,
      replaces: 1,
      understanding: 'Acima de dois mil',
    });

    expect(propose([partOf(comparison()), revised])).toMatchObject({
      understanding: 'Acima de dois mil',
      after: 'etapas.pedido.valor > 2000',
    });
  });

  it('warns about data that may not have run', () => {
    const data = {
      nodeId: 'alcada',
      branchId: 'alto',
      dataNodeId: 'pedir',
      dataKey: 'valor',
    };
    const unguaranteedData = [data, { ...data, branchId: 'normal' }];

    const proposed = propose([partOf(comparison())], { unguaranteedData });

    expect(proposed?.warnings).toEqual([
      'O bloco Pedido pode não ter rodado neste caminho; sem o dado, a escolha fica com uma pessoa',
    ]);
  });

  it.each([
    [undefined, true],
    [true, false],
  ])(
    'asks for the automatic decision when automatic is %s',
    (automatic, expected) => {
      const written =
        automatic === undefined ? {} : { decision: { automatic } };

      expect(propose([partOf(comparison())], { written })).toMatchObject({
        needsAutomaticDecision: expected,
      });
    },
  );

  it('shows the obligation before and after of a field', () => {
    const proposed = propose([partOf(fieldRule())], { target: FIELD });

    expect(proposed).toMatchObject({
      before: '',
      after: 'formulario.valor > 10',
      required: { before: false, after: true },
    });
  });

  it('shows the deadline before and after in Portuguese', () => {
    const written = {
      request: { dueIn: { amount: 3, unit: 'days' as const } },
    };

    const proposed = propose([partOf(deadline('2 weeks'))], {
      written,
      target: DEADLINE,
    });

    expect(proposed).toMatchObject({ before: '3 dias', after: '2 semanas' });
  });

  it('is nothing while no part brings an operation', () => {
    const question = partOf(comparison(), {
      content: { operations: [], openQuestions: [] },
    });

    expect(propose([question])).toBeUndefined();
  });
});

describe('ruleFailureMessage', () => {
  it('names the missing data', () => {
    expect(ruleFailureMessage('unknown_data')).toBe(
      'Não há dado anterior para o que você pediu',
    );
  });

  it('keeps the description texts for the other failures', () => {
    expect(ruleFailureMessage('timed_out')).toBe(
      suggestionFailureMessage('timed_out'),
    );
  });
});
