import { act, renderHook } from '@testing-library/react';

import type { BoardCard, BoardCardType, BoardLane } from './model/board';
import { DEFAULT_TYPE_KEY } from './model/search';
import { useBoardFilter } from './use-board-filter';

const order: BoardCardType = { id: 'order', name: 'Pedido', color: 'primary' };
const typed: BoardCard = { id: 'a', title: 'Notebooks', typeId: 'order' };
const plain: BoardCard = { id: 'b', title: 'Cadeiras' };
const lanes: readonly BoardLane[] = [
  { id: 'todo', title: 'A fazer', cards: [typed, plain] },
];

describe('useBoardFilter por tipo', () => {
  it('filtra pelos tipos marcados, inclusive o padrão, e limpa', () => {
    const hook = renderHook(
      ({ types }) =>
        useBoardFilter({ labels: [], types, keyPrefix: 'QD', lanes }),
      { initialProps: { types: [order] } },
    );
    const filterNow = () => hook.result.current;

    act(() => filterNow().toggleType('order'));
    expect(filterNow().filtering).toBe(true);
    expect(filterNow().matches(typed)).toBe(true);
    expect(filterNow().matches(plain)).toBe(false);

    act(() => filterNow().toggleType(DEFAULT_TYPE_KEY));
    expect(filterNow().activeTypes).toEqual(new Set(['', 'order']));
    expect(filterNow().matches(plain)).toBe(true);

    act(() => filterNow().toggleType('order'));
    expect(filterNow().matches(typed)).toBe(false);

    act(() => filterNow().clearTypes());
    expect(filterNow().filtering).toBe(false);
  });

  it('esquece o tipo marcado que saiu do catálogo', () => {
    const hook = renderHook(
      ({ types }) =>
        useBoardFilter({ labels: [], types, keyPrefix: 'QD', lanes }),
      { initialProps: { types: [order] } },
    );

    act(() => hook.result.current.toggleType('order'));
    hook.rerender({ types: [] });

    expect(hook.result.current.activeTypes.size).toBe(0);
    expect(hook.result.current.filtering).toBe(false);
  });
});
