import type {
  SuggestionOperation,
  SuggestionPart,
} from '@/shared/api/assistance-contract';
import { assemblingBlock } from './assembling-block';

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

function parts(
  ...operations: readonly (SuggestionOperation | null)[]
): readonly SuggestionPart[] {
  return operations.map((added, index) => ({
    seq: index + 1,
    kind: added ? 'operation' : 'understanding',
    understanding: '',
    sourceExcerpt: '',
    replaces: 0,
    reason: '',
    explained: false,
    content: added ? { operations: [added], openQuestions: [] } : {},
  }));
}

const STEP = operation({ type: 'addStep', id: 'n2', kind: 'human-task' });

describe('assemblingBlock', () => {
  it.each([
    ['bloco criado', operation({ type: 'addStep', id: 'n5' }), 'n5'],
    ['campo', operation({ type: 'addField', id: 'f1', nodeId: 'n2' }), 'n2'],
    [
      'ligação, pela origem',
      operation({ type: 'connect', nodeId: 'n3', targetId: 'n4' }),
      'n3',
    ],
  ])('aponta o da última parte: %s', (_title, last, expected) => {
    expect(assemblingBlock(parts(STEP, last))).toBe(expected);
  });

  it('não aponta nada sem operação', () => {
    expect(assemblingBlock([])).toBeUndefined();
    expect(assemblingBlock(parts(null))).toBeUndefined();
  });
});
