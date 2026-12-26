/** Um JSON Schema com uma referência interna (`$ref`), que entra, e uma externa, que fica de fora. */
export const PURCHASE_SCHEMA = {
  $schema: 'https://json-schema.org/draft/2020-12/schema',
  description: 'Pedido de compra aprovado',
  type: 'object',
  required: ['numero'],
  properties: {
    numero: { type: 'string' },
    endereco: { $ref: '#/$defs/endereco' },
    itens: {
      type: 'array',
      items: {
        type: 'object',
        properties: {
          preco: { type: 'number' },
          imposto: { $ref: 'https://exemplo.com.br/imposto.json' },
        },
      },
    },
  },
  $defs: {
    endereco: {
      type: 'object',
      required: ['rua'],
      properties: {
        rua: { type: 'string' },
        uf: { type: 'string', enum: ['SP', 'RJ'] },
      },
    },
  },
} as const;

/** O que o serviço responde para `PURCHASE_SCHEMA`. */
export const PURCHASE_CONVERSION = {
  structure: {
    type: 'object',
    properties: {
      numero: { type: 'string' },
      endereco: {
        type: 'object',
        properties: {
          rua: { type: 'string' },
          uf: { type: 'string', enum: ['SP', 'RJ'] },
        },
        required: ['rua'],
      },
      itens: {
        type: 'array',
        items: { type: 'object', properties: { preco: { type: 'number' } } },
      },
    },
    required: ['numero'],
  },
  collection: false,
  description: 'Pedido de compra aprovado',
  omissions: [
    {
      code: 'external-reference',
      path: 'itens[].imposto',
      message:
        'O campo "itens[].imposto" refere "https://exemplo.com.br/imposto.json", que está fora do arquivo. Nada é buscado em outro endereço, e essa parte ficou de fora.',
    },
  ],
} as const;
