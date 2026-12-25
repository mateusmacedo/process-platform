/** A amostra dos specs da correlação: as mensagens do pedido, com o número dele como chave. */
import type { JsonObject } from './execution/records';
import { MESSAGE_DECLARATIONS } from './process-messages';

export const NUMBER_PROPERTY_ID = 'prop-number';
export const NUMBER_PROPERTY = 'Número do pedido';
export const ORDER_KEY_ID = 'key-order';
export const ORDER_KEY = 'Pedido';

/**
 * As definições de `MESSAGE_DECLARATIONS` com a chave "Pedido", formada pela propriedade "Número do pedido", que sai do
 * campo `numero` da `pedido.recebido`.
 */
export const CORRELATION_DECLARATIONS: JsonObject = {
  ...MESSAGE_DECLARATIONS,
  correlationProperties: [
    {
      id: NUMBER_PROPERTY_ID,
      name: NUMBER_PROPERTY,
      type: 'number',
      retrievalExpressions: [
        {
          id: 'expression-order',
          messageRef: 'm-order',
          messagePath: 'mensagem.numero',
        },
      ],
    },
  ],
  correlationKeys: [
    {
      id: ORDER_KEY_ID,
      name: ORDER_KEY,
      correlationPropertyRefs: [NUMBER_PROPERTY_ID],
    },
  ],
};
