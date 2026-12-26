import type { ItemDefinition } from './declarations';

/** Um pedido de compra com um grupo, uma lista de valores e uma lista de grupos com outro grupo dentro. */
export const PURCHASE_ITEM: ItemDefinition = {
  id: 'pedido',
  collection: false,
  structure: {
    $schema: 'https://json-schema.org/draft/2020-12/schema',
    type: 'object',
    additionalProperties: false,
    properties: {
      numero: { type: 'string', title: 'Número', default: 'P-1' },
      endereco: {
        type: 'object',
        title: 'Endereço',
        additionalProperties: false,
        properties: {
          rua: { type: 'string' },
          uf: { type: 'string', enum: ['SP', 'RJ'] },
        },
        required: ['rua'],
      },
      canais: {
        type: 'array',
        title: 'Canais',
        items: { type: 'string', enum: ['site', 'loja'] },
      },
      datas: { type: 'array', items: { type: 'string', format: 'date' } },
      itens: {
        type: 'array',
        items: {
          type: 'object',
          properties: {
            preco: { type: 'number' },
            imposto: {
              type: 'object',
              properties: { aliquota: { type: 'number' } },
            },
          },
          required: ['preco'],
          additionalProperties: false,
        },
      },
    },
    required: ['numero', 'itens'],
  },
};
