import { itemKey } from './item-ref';

describe('itemKey', () => {
  it('dá a mesma chave ao mesmo item', () => {
    expect(itemKey({ nodeId: 'n3', branchId: 'b1' })).toBe(
      itemKey({ nodeId: 'n3', branchId: 'b1' }),
    );
  });

  it('distingue bloco, ramo e campo de mesmo identificador', () => {
    const keys = [
      itemKey({ nodeId: 'n3' }),
      itemKey({ nodeId: 'n3', branchId: 'b1' }),
      itemKey({ nodeId: 'n3', fieldId: 'b1' }),
      itemKey({ nodeId: 'n4', branchId: 'b1' }),
    ];

    expect(new Set(keys).size).toBe(4);
  });
});
