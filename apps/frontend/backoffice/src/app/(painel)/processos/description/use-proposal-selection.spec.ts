import { act, renderHook } from '@testing-library/react';

import type {
  SuggestionOperation,
  SuggestionPart,
} from '@/shared/api/assistance-contract';

import { connect, step } from './description-test-kit';
import { itemKey } from './model/item-ref';
import { useProposalSelection } from './use-proposal-selection';

function partOf(operation: SuggestionOperation, seq: number): SuggestionPart {
  return {
    seq,
    kind: 'operation',
    understanding: '',
    sourceExcerpt: '',
    replaces: 0,
    reason: '',
    explained: false,
    content: { operations: [operation], openQuestions: [] },
  };
}

const PARTS = [
  step('n1', 'start', 'Início'),
  step('n2', 'human-task', 'Informar pedido'),
  connect('n1', 'out', 'n2'),
].map((operation, index) => partOf(operation, index + 1));

function selection() {
  return renderHook(() => useProposalSelection(PARTS)).result;
}

const CHOICE = {
  kind: 'candidates',
  candidates: [{ kind: 'person', id: 'p-ana' }],
} as const;

describe('useProposalSelection', () => {
  it('leva junto a ligação do bloco desmarcado', () => {
    const result = selection();

    act(() => result.current.setIncluded({ nodeId: 'n2' }, false));

    expect(result.current.excluded).toEqual([{ nodeId: 'n2' }]);
    expect(result.current.dropped.map((item) => item.operation.type)).toEqual([
      'addStep',
      'connect',
    ]);
  });

  it('não repete o item desmarcado duas vezes e o devolve ao marcar', () => {
    const result = selection();

    act(() => result.current.setIncluded({ nodeId: 'n2' }, false));
    act(() => result.current.setIncluded({ nodeId: 'n2' }, false));
    const twice = result.current.excluded.length;
    act(() => result.current.setIncluded({ nodeId: 'n2' }, true));

    expect(twice).toBe(1);
    expect(result.current.excluded).toEqual([]);
    expect(result.current.dropped).toEqual([]);
  });

  it('guarda o responsável escolhido e o esquece quando a escolha é desfeita', () => {
    const result = selection();
    const key = itemKey({ nodeId: 'n2' });

    act(() => result.current.choose(key, CHOICE));
    const chosen = result.current.choices.get(key);
    act(() => result.current.choose(key, undefined));

    expect(chosen).toEqual(CHOICE);
    expect(result.current.choices.has(key)).toBe(false);
  });

  it('volta ao começo com o que foi desmarcado e escolhido', () => {
    const result = selection();
    act(() => result.current.setIncluded({ nodeId: 'n2' }, false));
    act(() => result.current.choose(itemKey({ nodeId: 'n2' }), CHOICE));

    act(() => result.current.reset());

    expect(result.current.excluded).toEqual([]);
    expect(result.current.choices.size).toBe(0);
  });
});
