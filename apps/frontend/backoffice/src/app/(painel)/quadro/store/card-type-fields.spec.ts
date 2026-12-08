import type { CardFieldDefinition } from '../model/card-field-types';
import {
  fieldsOfSchema,
  fieldValuesOf,
  schemaOfFields,
} from './card-type-fields';

const FIELDS: readonly CardFieldDefinition[] = [
  { name: 'valor', title: 'Valor', type: 'number', required: true },
  {
    name: 'entrega',
    title: 'Entrega',
    type: 'string',
    date: true,
    required: false,
  },
  {
    name: 'estado',
    title: 'Estado',
    type: 'string',
    options: ['novo', 'usado'],
    defaultValue: 'novo',
    required: false,
  },
  { name: 'urgente', title: 'Urgente', type: 'boolean', required: false },
];

describe('schemaOfFields', () => {
  it('monta o recorte de JSON Schema com a ordem da tela e os obrigatórios', () => {
    expect(schemaOfFields(FIELDS)).toEqual({
      $schema: 'https://json-schema.org/draft/2020-12/schema',
      type: 'object',
      additionalProperties: false,
      properties: {
        valor: { type: 'number', title: 'Valor' },
        entrega: { type: 'string', title: 'Entrega', format: 'date' },
        estado: {
          type: 'string',
          title: 'Estado',
          enum: ['novo', 'usado'],
          default: 'novo',
        },
        urgente: { type: 'boolean', title: 'Urgente' },
      },
      required: ['valor'],
    });
    expect(Object.keys(schemaOfFields(FIELDS).properties as object)).toEqual([
      'valor',
      'entrega',
      'estado',
      'urgente',
    ]);
  });

  it('monta o esquema de um tipo sem campos', () => {
    expect(schemaOfFields([])).toMatchObject({ properties: {}, required: [] });
  });
});

describe('fieldsOfSchema', () => {
  it('lê de volta os campos que o painel escreveu', () => {
    expect(fieldsOfSchema(schemaOfFields(FIELDS))).toEqual(
      FIELDS.map((field) => ({
        date: undefined,
        options: undefined,
        defaultValue: undefined,
        ...field,
      })),
    );
  });

  it('usa o nome do campo como rótulo quando o esquema não dá título', () => {
    expect(
      fieldsOfSchema({
        properties: { nota: { type: 'string' } },
      }),
    ).toEqual([
      expect.objectContaining({ name: 'nota', title: 'nota', required: false }),
    ]);
  });

  it('deixa de fora o campo fora do recorte e as opções que não são texto, número ou sim e não', () => {
    const fields = fieldsOfSchema({
      properties: {
        tipoDesconhecido: { type: 'object' },
        semTipo: { title: 'Sem tipo' },
        solto: 'texto',
        escolha: { type: 'string', enum: ['a', 1, true, null, {}] },
        padrao: { type: 'number', default: { x: 1 } },
      },
      required: ['escolha', 7],
    });

    expect(fields.map((field) => field.name)).toEqual(['escolha', 'padrao']);
    expect(fields[0]).toMatchObject({
      options: ['a', 1, true],
      required: true,
    });
    expect(fields[1].defaultValue).toBeUndefined();
  });

  it('lê as opções como ausentes quando o enum não é uma lista', () => {
    expect(
      fieldsOfSchema({
        properties: { estado: { type: 'string', enum: 'a' } },
      })[0].options,
    ).toBeUndefined();
  });

  it.each([
    ['sem propriedades', {}],
    ['com propriedades que não são objeto', { properties: ['valor'] }],
  ])('lê como sem campos o esquema %s', (_caso, schema) => {
    expect(fieldsOfSchema(schema)).toEqual([]);
  });

  it('lê como nenhum obrigatório o esquema cujo `required` não é uma lista', () => {
    expect(
      fieldsOfSchema({
        properties: { valor: { type: 'number' } },
        required: 'valor',
      })[0].required,
    ).toBe(false);
  });
});

describe('fieldValuesOf', () => {
  it('guarda texto, número e sim e não, e deixa de fora o resto', () => {
    expect(
      fieldValuesOf({
        nota: 'ok',
        valor: 10,
        urgente: false,
        lista: [1],
        objeto: { a: 1 },
        nada: null,
        indefinido: undefined,
      }),
    ).toEqual({ nota: 'ok', valor: 10, urgente: false });
  });
});
