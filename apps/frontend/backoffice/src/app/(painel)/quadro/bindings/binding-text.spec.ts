import type { BindingData } from '@/shared/api/binding-contract';

import { bindingText } from './binding-text';

const AT_CAPACITY_LINE =
  'Quando a coluna do marco estiver cheia: esperar uma vaga.';

const NAMES = { lanes: [], cardTypes: [] };

const BINDING: BindingData = {
  bindingKey: 'binding-1',
  version: 1,
  trigger: {
    kind: 'column',
    columnId: 'todo',
    cardTypeMatch: 'any',
    cardTypeId: null,
  },
  processId: 'process-1',
  processVersion: 1,
  milestones: [{ milestone: 'Em análise', columnId: 'doing' }],
  guardedColumnIds: [],
  manualColumnChangesDuringRun: 'allowed',
  onAutomatedMoveAtCapacity: 'wait',
  activatedBy: 'person-1',
  activatedAt: '2026-12-12T10:00:00.000Z',
};

describe('bindingText', () => {
  it('com marcos, diz o que fazer quando a coluna do marco está cheia', () => {
    const text = bindingText({ binding: BINDING, names: NAMES });

    expect(text.lines).toContain(AT_CAPACITY_LINE);
  });

  it('sem marcos, não fala da coluna cheia', () => {
    const text = bindingText({
      binding: { ...BINDING, milestones: [] },
      names: NAMES,
    });

    expect(text.lines).not.toContain(AT_CAPACITY_LINE);
    expect(text.lines).toContain(
      'Marcos: nenhum leva o cartão a outra coluna.',
    );
  });
});
