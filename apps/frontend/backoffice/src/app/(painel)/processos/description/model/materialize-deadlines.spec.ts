import type { SuggestionOperation } from '@/shared/api/assistance-contract';
import type { Graph } from '../../model/blocks';
import { block, sequentialIds } from '../../model/test-graph';
import { applyDeadlines, readSuggestedDuration } from './materialize-deadlines';
import { createAssembly } from './materialize-state';

function deadlineOf(nodeId: string, value: string): SuggestionOperation {
  return {
    type: 'setDeadline',
    id: '',
    nodeId,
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
    value,
    assignee: '',
  };
}

function apply(type: string) {
  const level: Graph = {
    nodes: [block({ id: 'bloco', type })],
    edges: [],
  };
  const assembly = createAssembly({ level, createId: sequentialIds() });
  const operation = deadlineOf('bloco', '2 days');
  applyDeadlines({
    assembly,
    steps: [{ seq: 1, operation, sourceExcerpt: '' }],
  });
  return assembly.nodes[0]?.data;
}

describe('readSuggestedDuration', () => {
  it.each([
    ['1 minutes', { amount: 1, unit: 'minutes' }],
    ['3 hours', { amount: 3, unit: 'hours' }],
    ['2 days', { amount: 2, unit: 'days' }],
    ['999 weeks', { amount: 999, unit: 'weeks' }],
  ])('reads %s', (value, duration) => {
    expect(readSuggestedDuration(value)).toEqual(duration);
  });

  it.each([
    '0 days',
    '1000 days',
    '1.5 days',
    '2 dias',
    '2 months',
    '2',
    'days',
    '',
  ])('refuses "%s"', (value) => {
    expect(readSuggestedDuration(value)).toBeUndefined();
  });
});

describe('applyDeadlines', () => {
  const twoDays = { amount: 2, unit: 'days' };

  it.each(['human-task', 'approval'])('writes dueIn on %s', (type) => {
    expect(apply(type)).toMatchObject({ dueIn: twoDays });
  });

  it('writes deadline on the event wait', () => {
    expect(apply('wait-event')).toMatchObject({ deadline: twoDays });
  });

  it('leaves a block without deadline untouched', () => {
    expect(apply('decision')).toEqual({ label: 'bloco' });
  });
});
