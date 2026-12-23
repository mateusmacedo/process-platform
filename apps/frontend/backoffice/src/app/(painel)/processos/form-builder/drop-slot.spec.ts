import { indexInSlot, slotAt } from './drop-slot';

describe('slotAt', () => {
  const middles = [50, 150, 250];

  it.each([
    { where: 'acima do primeiro campo', pointerY: 10, slot: 0 },
    { where: 'entre o primeiro e o segundo', pointerY: 100, slot: 1 },
    { where: 'entre o segundo e o terceiro', pointerY: 200, slot: 2 },
    { where: 'abaixo do último campo', pointerY: 400, slot: 3 },
    { where: 'no meio de um campo, ainda antes dele', pointerY: 150, slot: 1 },
  ])('aponta o vão $slot com o ponteiro $where', ({ pointerY, slot }) => {
    expect(slotAt({ pointerY, middles })).toBe(slot);
  });

  it('aponta o único vão da lista vazia', () => {
    expect(slotAt({ pointerY: 300, middles: [] })).toBe(0);
  });
});

describe('indexInSlot', () => {
  it.each([
    { movement: 'ao subir', slot: 0, fromIndex: 2, index: 0 },
    { movement: 'ao descer', slot: 3, fromIndex: 0, index: 2 },
    { movement: 'no vão antes dele', slot: 1, fromIndex: 1, index: 1 },
    { movement: 'no vão depois dele', slot: 2, fromIndex: 1, index: 1 },
  ])(
    'dá a posição $index ao campo solto $movement',
    ({ slot, fromIndex, index }) => {
      expect(indexInSlot({ slot, fromIndex })).toBe(index);
    },
  );
});
