import type {
  SuggestionOperation,
  SuggestionPart,
  SuggestionPartKind,
} from '@/shared/api/assistance-contract';
import { proposalSteps } from './proposal-steps';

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

interface PartParams {
  readonly seq: number;
  readonly kind?: SuggestionPartKind;
  readonly added?: SuggestionOperation;
  readonly excerpt?: string;
  readonly replaces?: number;
}

function part({
  seq,
  kind = 'operation',
  added,
  excerpt = '',
  replaces = 0,
}: PartParams): SuggestionPart {
  return {
    seq,
    kind,
    understanding: '',
    sourceExcerpt: excerpt,
    replaces,
    reason: '',
    explained: false,
    content: added ? { operations: [added], openQuestions: [] } : {},
  };
}

const START = operation({ type: 'addStep', id: 'n1', kind: 'start' });
const ASK = operation({
  type: 'addStep',
  id: 'n2',
  kind: 'human-task',
  label: 'Informar pedido',
});
const REVISED = { ...ASK, label: 'Fazer pedido' };

describe('proposalSteps', () => {
  it('ignora parte sem operação e mantém a ordem de chegada', () => {
    const steps = proposalSteps([
      part({ seq: 1, kind: 'understanding' }),
      part({ seq: 2, added: START }),
      part({ seq: 3, added: ASK, excerpt: 'informa o valor' }),
    ]);

    expect(steps).toEqual([
      { seq: 2, operation: START, sourceExcerpt: '' },
      { seq: 3, operation: ASK, sourceExcerpt: 'informa o valor' },
    ]);
  });

  it('a revisão troca a operação e o trecho e mantém o seq e o lugar', () => {
    const steps = proposalSteps([
      part({ seq: 1, added: ASK, excerpt: 'informa o valor' }),
      part({ seq: 2, added: START }),
      part({
        seq: 3,
        kind: 'revision',
        added: REVISED,
        excerpt: 'faz o pedido',
        replaces: 1,
      }),
    ]);

    expect(steps).toEqual([
      { seq: 1, operation: REVISED, sourceExcerpt: 'faz o pedido' },
      { seq: 2, operation: START, sourceExcerpt: '' },
    ]);
  });
});
