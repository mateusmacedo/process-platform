import { isDataList, representedItem } from './data-lists';
import { type Declarations, EMPTY_DECLARATIONS } from './declarations';

const DECLARATIONS: Declarations = {
  ...EMPTY_DECLARATIONS,
  itemDefinitions: [{ id: 'pedido' }, { id: 'recibos', collection: true }],
};

describe('objeto de dados que é uma lista', () => {
  it('segue a marca do item que ele representa, mesmo com outra marca nele', () => {
    const listOf = (itemRef: string, collection?: boolean) =>
      isDataList({ data: { itemRef, collection }, declarations: DECLARATIONS });

    expect(listOf('recibos')).toBe(true);
    expect(listOf('pedido', true)).toBe(false);
  });

  it('sem item, ou com um que não existe mais, segue a própria marca', () => {
    const data = { itemRef: 'sumiu', collection: true };

    expect(representedItem({ data, declarations: DECLARATIONS })).toBe(
      undefined,
    );
    expect(isDataList({ data, declarations: DECLARATIONS })).toBe(true);
    expect(isDataList({ data: {}, declarations: DECLARATIONS })).toBe(false);
  });
});
