import { ORDER_ITEM } from './declarations-test-kit';
import { PURCHASE_ITEM } from './item-structure-test-kit';
import {
  countFields,
  holdsFields,
  innerFieldsOf,
  type StructureField,
  structureFieldsOf,
  withStructureFields,
} from './structure-fields';

const TOTAL: StructureField = {
  name: 'total',
  title: '',
  type: 'number',
  options: [],
  required: false,
  defaultValue: 3,
};

function fieldNamed(name: string): StructureField {
  const field = structureFieldsOf(PURCHASE_ITEM).find(
    (candidate) => candidate.name === name,
  );
  if (field === undefined) {
    throw new Error(`campo ${name} fora do exemplo`);
  }
  return field;
}

describe('structureFieldsOf', () => {
  it('lê os campos simples, os grupos e as listas na ordem do documento', () => {
    const fields = structureFieldsOf(PURCHASE_ITEM);

    expect(fields.map(({ name, type }) => [name, type])).toEqual([
      ['numero', 'text'],
      ['endereco', 'group'],
      ['canais', 'list'],
      ['datas', 'list'],
      ['itens', 'list'],
    ]);
    expect(structureFieldsOf({ id: 'vazio' })).toEqual([]);
    expect(structureFieldsOf(undefined)).toEqual([]);
  });

  it('lê cada campo simples com o tipo que a tela mostra', () => {
    const fields = structureFieldsOf(ORDER_ITEM);

    expect(fields.map(({ type }) => type)).toEqual([
      'text',
      'number',
      'boolean',
      'date',
      'choice',
    ]);
    expect(fields[0]).toMatchObject({
      name: 'motivo',
      title: 'Motivo',
      required: true,
    });
    expect(fields[4]).toMatchObject({ options: ['site', 'loja'] });
    expect(structureFieldsOf(PURCHASE_ITEM)[0]).toEqual({
      name: 'numero',
      title: 'Número',
      type: 'text',
      options: [],
      required: true,
      defaultValue: 'P-1',
    });
  });

  it('lê o grupo com o título, a obrigação e os campos de dentro', () => {
    expect(fieldNamed('endereco')).toEqual({
      type: 'group',
      name: 'endereco',
      title: 'Endereço',
      required: false,
      closed: true,
      fields: [
        expect.objectContaining({ name: 'rua', type: 'text', required: true }),
        expect.objectContaining({
          name: 'uf',
          type: 'choice',
          options: ['SP', 'RJ'],
          required: false,
        }),
      ],
    });
  });

  it('lê o que cada item da lista guarda: um valor simples ou um grupo', () => {
    expect(fieldNamed('canais')).toMatchObject({
      title: 'Canais',
      item: { type: 'choice', options: ['site', 'loja'] },
    });
    expect(fieldNamed('datas')).toMatchObject({
      title: '',
      item: { type: 'date', options: [] },
    });
    expect(fieldNamed('itens')).toMatchObject({
      required: true,
      item: { type: 'group', closed: true },
    });
  });

  it('lê como vazio o grupo que o documento traz sem campos', () => {
    const fields = structureFieldsOf({
      id: 'x',
      structure: { type: 'object', properties: { g: { type: 'object' } } },
    });

    expect(fields[0]).toMatchObject({ type: 'group', fields: [] });
  });
});

describe('withStructureFields', () => {
  it.each([
    ['com grupos e listas', PURCHASE_ITEM],
    ['só com campos simples', ORDER_ITEM],
  ])('grava de volta a mesma estrutura %s', (_what, item) => {
    const fields = structureFieldsOf(item);

    expect(withStructureFields({ item, fields })).toEqual(item);
  });

  it('cria a estrutura do item sem ela, com o valor inicial e sem obrigatórios', () => {
    const item = withStructureFields({
      item: { id: 'novo' },
      fields: [TOTAL],
    });

    expect(item).toEqual({
      id: 'novo',
      structure: {
        type: 'object',
        properties: { total: { type: 'number', default: 3 } },
      },
    });
  });

  it('tira a obrigação que ninguém mais tem e mantém o resto da estrutura', () => {
    const item = withStructureFields({
      item: PURCHASE_ITEM,
      fields: [TOTAL],
    });

    expect(item.structure).toEqual({
      $schema: 'https://json-schema.org/draft/2020-12/schema',
      type: 'object',
      additionalProperties: false,
      properties: { total: { type: 'number', default: 3 } },
    });
  });

  it('tira a estrutura do item que fica sem campos', () => {
    expect(withStructureFields({ item: PURCHASE_ITEM, fields: [] })).toEqual({
      id: 'pedido',
      collection: false,
    });
  });
});

describe('campos de dentro', () => {
  it('dá os do grupo e os do grupo de cada item da lista', () => {
    const names = (field: StructureField) =>
      innerFieldsOf(field).map((inner) => inner.name);

    expect(names(fieldNamed('endereco'))).toEqual(['rua', 'uf']);
    expect(names(fieldNamed('itens'))).toEqual(['preco', 'imposto']);
    expect(names(fieldNamed('canais'))).toEqual([]);
    expect(names(fieldNamed('numero'))).toEqual([]);
  });

  it('diz quem guarda campos: o grupo e a lista de grupos', () => {
    expect(holdsFields(fieldNamed('endereco'))).toBe(true);
    expect(holdsFields(fieldNamed('itens'))).toBe(true);
    expect(holdsFields(fieldNamed('canais'))).toBe(false);
    expect(holdsFields(fieldNamed('numero'))).toBe(false);
  });

  it('conta os campos de todos os níveis', () => {
    expect(countFields(structureFieldsOf(PURCHASE_ITEM))).toBe(10);
    expect(countFields([])).toBe(0);
  });
});
