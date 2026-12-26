import type { ProcessIssue } from './issues';
import { PURCHASE_ITEM } from './item-structure-test-kit';
import { structureFieldsOf } from './structure-fields';
import { placeIssues } from './structure-issues';

function issue(itemId: string | undefined): ProcessIssue {
  return {
    key: `k:${itemId}`,
    message: `Problema em ${itemId}`,
    severity: 'error',
    itemId,
  };
}

function place(itemIds: readonly (string | undefined)[]) {
  return placeIssues({
    issues: itemIds.map(issue),
    itemId: 'pedido',
    fields: structureFieldsOf(PURCHASE_ITEM),
  });
}

describe('placeIssues', () => {
  it('põe cada problema no campo do caminho, em qualquer nível', () => {
    const { byPath, ofItem } = place([
      'pedido.numero',
      'pedido.endereco.rua',
      'pedido.itens[].preco',
      'pedido.itens[].imposto.aliquota',
    ]);

    expect([...byPath.keys()]).toEqual([
      'numero',
      'endereco.rua',
      'itens[].preco',
      'itens[].imposto.aliquota',
    ]);
    expect(ofItem).toEqual([]);
  });

  it('junta no campo da lista o problema da lista e o de cada item dela', () => {
    const { byPath } = place(['pedido.canais', 'pedido.canais[]']);

    expect(byPath.get('canais')).toEqual([
      issue('pedido.canais'),
      issue('pedido.canais[]'),
    ]);
  });

  it('deixa no item o problema dele e o de um campo que a estrutura não tem', () => {
    const { byPath, ofItem } = place([
      'pedido',
      'pedido.sumiu',
      'pedido.endereco.sumiu',
      undefined,
    ]);

    expect(byPath.size).toBe(0);
    expect(ofItem).toHaveLength(4);
  });
});
