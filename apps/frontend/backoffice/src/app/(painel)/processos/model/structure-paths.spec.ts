import { PURCHASE_ITEM } from './item-structure-test-kit';
import { structureFieldsOf } from './structure-fields';
import { fieldPaths, fieldTitle, leafPaths } from './structure-paths';

const FIELDS = structureFieldsOf(PURCHASE_ITEM);

describe('caminhos dos campos de uma estrutura', () => {
  it('dá cada campo pelo caminho e pelo nome, com os do grupo depois dele', () => {
    const paths = fieldPaths(FIELDS).map(({ path, label }) => [path, label]);

    expect(paths).toEqual([
      ['numero', 'Número'],
      ['endereco', 'Endereço'],
      ['endereco.rua', 'Endereço: rua'],
      ['endereco.uf', 'Endereço: uf'],
      ['canais', 'Canais'],
      ['datas', 'datas'],
      ['itens', 'itens'],
    ]);
  });

  it('para na lista, que não se lê pela posição', () => {
    const paths = fieldPaths(FIELDS).map(({ path }) => path);

    expect(paths).not.toContain('itens.preco');
  });

  it('segue por grupos dentro de grupos', () => {
    const [deep] = fieldPaths([
      {
        type: 'group',
        name: 'cliente',
        title: 'Cliente',
        required: false,
        closed: false,
        fields: FIELDS,
      },
    ]).filter(({ path }) => path.endsWith('rua'));

    expect(deep).toMatchObject({
      path: 'cliente.endereco.rua',
      label: 'Cliente: Endereço: rua',
    });
  });

  it('separa os que levam a um valor ou a uma lista', () => {
    const paths = leafPaths(FIELDS).map(({ path }) => path);

    expect(paths).toEqual([
      'numero',
      'endereco.rua',
      'endereco.uf',
      'canais',
      'datas',
      'itens',
    ]);
  });

  it('chama pelo nome o campo com o título em branco', () => {
    expect(fieldTitle({ title: '  ', name: 'rua' })).toBe('rua');
  });
});
