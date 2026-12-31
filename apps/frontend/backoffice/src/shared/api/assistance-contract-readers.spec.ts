import {
  toPartContent,
  toSuggestion,
  toUnguaranteedData,
} from './assistance-contract-readers';

const DATA = {
  nodeId: 'alcada',
  branchId: 'alto',
  dataNodeId: 'pedir',
  dataKey: 'valor',
};

describe('toUnguaranteedData', () => {
  it('reads the data of the proposal', () => {
    expect(toUnguaranteedData({ unguaranteedData: [DATA] })).toEqual([DATA]);
  });

  it.each([undefined, null, {}, { unguaranteedData: 'x' }])(
    'is empty for the proposal %j',
    (proposal) => {
      expect(toUnguaranteedData(proposal)).toEqual([]);
    },
  );

  it('drops the item outside the contract', () => {
    const proposal = { unguaranteedData: [{ nodeId: 'alcada' }, DATA] };

    expect(toUnguaranteedData(proposal)).toEqual([DATA]);
  });
});

describe('toSuggestion with a proposal', () => {
  it('keeps the data that may not have run', () => {
    const suggestion = {
      id: 's-1',
      status: 'ready',
      partial: false,
      testAnswer: false,
      parts: [],
      proposal: { unguaranteedData: [DATA] },
    };

    expect(toSuggestion(suggestion)?.proposal).toEqual({
      unguaranteedData: [DATA],
    });
  });
});

describe('toPartContent with a deadline', () => {
  it('keeps the setDeadline operation', () => {
    const operation = { type: 'setDeadline', nodeId: 'pedir', value: '2 days' };

    const content = toPartContent({ operations: [operation] });

    expect(content.operations).toMatchObject([operation]);
  });
});
