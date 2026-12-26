import type { Declarations, ItemDefinition } from './declarations';
import { EVENT_DECLARATIONS } from './declarations-test-kit';

/** Uma carga com um objeto que tem outro dentro, uma lista de valores e uma lista de objetos. */
export const STRUCTURED_ITEM: ItemDefinition = {
  id: 'pedido_invalido',
  structure: {
    type: 'object',
    properties: {
      motivo: { type: 'string', title: 'Motivo' },
      cliente: {
        type: 'object',
        title: 'Cliente',
        properties: {
          nome: { type: 'string', title: 'Nome' },
          idade: { type: 'number', title: 'Idade' },
          vip: { type: 'boolean', title: 'Cliente antigo' },
          endereco: {
            type: 'object',
            title: 'Endereço',
            properties: { cidade: { type: 'string', title: 'Cidade' } },
          },
        },
        required: ['nome'],
      },
      canais: {
        type: 'array',
        title: 'Canais',
        items: { type: 'string', enum: ['site', 'loja'] },
      },
      itens: {
        type: 'array',
        title: 'Itens',
        items: {
          type: 'object',
          properties: {
            produto: { type: 'string', title: 'Produto' },
            quantidade: { type: 'number', title: 'Quantidade' },
          },
          required: ['produto'],
        },
      },
    },
    required: ['motivo'],
  },
};

/** As declarações do exemplo, com a carga estruturada no erro, na escalação, no sinal e na mensagem. */
export const STRUCTURED_DECLARATIONS: Declarations = {
  ...EVENT_DECLARATIONS,
  itemDefinitions: [STRUCTURED_ITEM],
};
