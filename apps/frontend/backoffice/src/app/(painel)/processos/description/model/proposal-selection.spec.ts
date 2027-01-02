import type { SuggestionOperation } from '@/shared/api/assistance-contract';
import { selectSteps } from './proposal-selection';
import type { ProposalStep } from './proposal-steps';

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

const OPERATIONS = {
  ask: operation({ type: 'addStep', id: 'pedido', kind: 'human-task' }),
  amount: operation({ type: 'addField', id: 'valor', nodeId: 'pedido' }),
  urgent: operation({ type: 'addField', id: 'urgente', nodeId: 'pedido' }),
  reason: operation({ type: 'addField', id: 'motivo', nodeId: 'pedido' }),
  reasonRule: operation({
    type: 'setFieldRule',
    nodeId: 'pedido',
    fieldId: 'motivo',
    dataKey: 'urgente',
  }),
  decision: operation({ type: 'addStep', id: 'alcada', kind: 'decision' }),
  high: operation({ type: 'addBranch', id: 'alto', nodeId: 'alcada' }),
  other: operation({ type: 'addBranch', id: 'demais', nodeId: 'alcada' }),
  board: operation({ type: 'addStep', id: 'diretoria', kind: 'approval' }),
  join: operation({ type: 'addStep', id: 'juncao', kind: 'merge' }),
  toDecision: operation({
    type: 'connect',
    nodeId: 'pedido',
    port: 'out',
    targetId: 'alcada',
  }),
  toBoard: operation({
    type: 'connect',
    nodeId: 'alcada',
    port: 'alto',
    targetId: 'diretoria',
  }),
  otherToJoin: operation({
    type: 'connect',
    nodeId: 'alcada',
    port: 'demais',
    targetId: 'juncao',
  }),
  boardToJoin: operation({
    type: 'connect',
    nodeId: 'diretoria',
    port: 'approved',
    targetId: 'juncao',
  }),
  comparison: operation({
    type: 'setBranchComparison',
    nodeId: 'alcada',
    branchId: 'alto',
    dataNodeId: 'pedido',
    dataKey: 'valor',
  }),
  byDefault: operation({
    type: 'setDefaultBranch',
    nodeId: 'alcada',
    branchId: 'demais',
  }),
  boardOwner: operation({
    type: 'setAssignee',
    nodeId: 'diretoria',
    assignee: 'Diretoria',
  }),
} as const;

type Name = keyof typeof OPERATIONS;

const STEPS: readonly ProposalStep[] = Object.values(OPERATIONS).map(
  (value, index) => ({ seq: index + 1, operation: value, sourceExcerpt: '' }),
);

function without(...names: readonly Name[]) {
  const gone = new Set(names.map((name) => OPERATIONS[name]));
  return STEPS.filter((step) => !gone.has(step.operation));
}

function only(...names: readonly Name[]) {
  const kept = new Set(names.map((name) => OPERATIONS[name]));
  return STEPS.filter((step) => kept.has(step.operation));
}

describe('selectSteps', () => {
  it('sem nada desmarcado, devolve todos os passos', () => {
    expect(selectSteps({ steps: STEPS, excluded: [] })).toEqual({
      steps: STEPS,
      dropped: [],
    });
  });

  it.each<[string, { nodeId: string; fieldId?: string }, readonly Name[]]>([
    [
      'tirar a aprovação tira as ligações e o responsável dela',
      { nodeId: 'diretoria' },
      ['board', 'toBoard', 'boardToJoin', 'boardOwner'],
    ],
    [
      'tirar um campo tira a comparação que o lê, e o ramo fica',
      { nodeId: 'pedido', fieldId: 'valor' },
      ['amount', 'comparison'],
    ],
    [
      'tirar o campo citado pela regra tira a regra de outro campo',
      { nodeId: 'pedido', fieldId: 'urgente' },
      ['urgent', 'reasonRule'],
    ],
    [
      'tirar o campo com regra tira a regra dele',
      { nodeId: 'pedido', fieldId: 'motivo' },
      ['reason', 'reasonRule'],
    ],
    [
      'tirar a Convergência desfaz as ligações que chegam nela',
      { nodeId: 'juncao' },
      ['join', 'otherToJoin', 'boardToJoin'],
    ],
    [
      'tirar a decisão tira ramos, comparação, padrão e ligações',
      { nodeId: 'alcada' },
      [
        'decision',
        'high',
        'other',
        'toDecision',
        'toBoard',
        'otherToJoin',
        'comparison',
        'byDefault',
      ],
    ],
  ])('%s', (_title, excluded, gone) => {
    const selection = selectSteps({ steps: STEPS, excluded: [excluded] });

    expect(selection.steps).toEqual(without(...gone));
    const [, ...dependents] = gone;
    expect(selection.dropped).toEqual(
      expect.arrayContaining(only(...dependents)),
    );
    for (const step of selection.dropped) {
      expect(only(...gone)).toContain(step);
    }
  });

  it('tira a entrada de atividade que cita o bloco ou o campo desmarcado', () => {
    const input = (nodeId: string, value: string) =>
      operation({ type: 'setActivityInput', nodeId, key: 'texto', value });
    const steps = [
      input('aviso', 'Pedido de {{pedido.valor}}'),
      input('aviso', '{{outro.valor}}'),
      input('aviso', 'Sem dado'),
      operation({ type: 'reconnect', edgeId: 'e-1', targetId: 'pedido' }),
    ].map((value, index) => ({
      seq: index + 1,
      operation: value,
      sourceExcerpt: '',
    }));
    const kept = (excluded: { nodeId: string; fieldId?: string }) =>
      selectSteps({ steps, excluded: [excluded] }).steps.map(({ seq }) => seq);

    expect(kept({ nodeId: 'pedido' })).toEqual([2, 3]);
    expect(kept({ nodeId: 'pedido', fieldId: 'valor' })).toEqual([2, 3, 4]);
    expect(kept({ nodeId: 'aviso' })).toEqual([4]);
  });
});
