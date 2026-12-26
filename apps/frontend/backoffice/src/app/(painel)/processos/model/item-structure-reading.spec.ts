import type { ItemStructure } from './declarations';
import { readItemStructure } from './item-structure-reading';
import { PURCHASE_ITEM } from './item-structure-test-kit';

function read(value: unknown) {
  const tally = { count: 0 };
  return { structure: readItemStructure(value, tally), tally };
}

/** A estrutura com um campo só, chamado `campo`, no formato dado. */
function readField(schema: unknown) {
  const { structure, tally } = read({
    type: 'object',
    properties: { campo: schema },
  });
  return { field: structure?.properties.campo, count: tally.count };
}

describe('readItemStructure', () => {
  it('lê os grupos e as listas em todos os níveis, sem perder nada nem contar ajuste', () => {
    const { structure, tally } = read(PURCHASE_ITEM.structure);

    expect(structure).toEqual(PURCHASE_ITEM.structure);
    expect(tally.count).toBe(0);
  });

  it('mantém a ordem dos campos do documento em cada nível', () => {
    const { structure } = read(PURCHASE_ITEM.structure);

    expect(Object.keys(structure?.properties ?? {})).toEqual([
      'numero',
      'endereco',
      'canais',
      'datas',
      'itens',
    ]);
  });

  it('não dá estrutura quando o item não a declara ou quando ela não é um objeto', () => {
    expect(read(undefined)).toEqual({
      structure: undefined,
      tally: { count: 0 },
    });
    expect(read(null).tally.count).toBe(0);
    expect(read('x').tally.count).toBe(1);
    expect(read({ type: 'array', items: { type: 'string' } })).toEqual({
      structure: undefined,
      tally: { count: 1 },
    });
  });

  it('lê a raiz sem campos como vazia e o grupo sem campos como veio', () => {
    expect(read({ type: 'object' }).structure).toEqual({
      type: 'object',
      properties: {},
    });
    expect(readField({ type: 'object' })).toEqual({
      field: { type: 'object' },
      count: 0,
    });
    expect(readField({ type: 'object', properties: {} })).toEqual({
      field: { type: 'object', properties: {} },
      count: 0,
    });
  });

  it('guarda o campo que tem o nome de um membro de todo objeto', () => {
    const value: unknown = JSON.parse(
      '{"type":"object","properties":{"__proto__":{"type":"string"},"toString":{"type":"object","properties":{"valueOf":{"type":"number"}}}},"required":["toString"]}',
    );

    const { structure, tally } = read(value);

    expect(JSON.stringify(structure)).toBe(JSON.stringify(value));
    expect(tally.count).toBe(0);
  });

  it('não aceita como obrigatório o que o objeto só herda', () => {
    const { structure, tally } = read({
      type: 'object',
      properties: { ok: { type: 'string' } },
      required: ['ok', 'toString', 1],
    });

    expect(structure?.required).toEqual(['ok']);
    expect(tally.count).toBe(2);
  });

  it.each<[string, unknown]>([
    ['a lista sem os itens', { type: 'array' }],
    [
      'a lista de listas',
      { type: 'array', items: { type: 'array', items: { type: 'string' } } },
    ],
    ['o tipo desconhecido', { type: 'integer' }],
    ['o que não é um esquema', 'x'],
  ])('tira do documento %s e conta o ajuste', (_what, schema) => {
    expect(readField(schema)).toEqual({ field: undefined, count: 1 });
  });

  it.each<[string, unknown, ItemStructure['properties'][string]]>([
    [
      'o membro que o campo não aceita',
      { type: 'string', minLength: 3 },
      { type: 'string' },
    ],
    [
      'o título de cada item de uma lista',
      { type: 'array', items: { type: 'string', title: 'Canal' } },
      { type: 'array', items: { type: 'string' } },
    ],
    [
      'o título do grupo de cada item de uma lista',
      { type: 'array', items: { type: 'object', title: 'Item' } },
      { type: 'array', items: { type: 'object' } },
    ],
    [
      'o membro que a lista não aceita',
      { type: 'array', items: { type: 'number' }, minItems: 1 },
      { type: 'array', items: { type: 'number' } },
    ],
    [
      'o grupo aberto a outros campos',
      { type: 'object', additionalProperties: true },
      { type: 'object' },
    ],
    [
      'os campos que não são um objeto',
      { type: 'object', properties: 'x' },
      { type: 'object', properties: {} },
    ],
    [
      'a obrigação que não é uma lista',
      { type: 'object', properties: {}, required: 'x' },
      { type: 'object', properties: {} },
    ],
    [
      'a obrigação de um campo que não existe',
      { type: 'object', properties: {}, required: ['x'] },
      { type: 'object', properties: {} },
    ],
  ])('mantém o campo e conta %s', (_what, schema, field) => {
    expect(readField(schema)).toEqual({ field, count: 1 });
  });
});
