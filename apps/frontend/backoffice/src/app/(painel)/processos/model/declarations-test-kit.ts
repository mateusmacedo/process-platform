import type { Declarations, ItemDefinition } from './declarations';

/** A estrutura de exemplo, com um campo obrigatório de cada tipo que a tela edita. */
export const ORDER_ITEM: ItemDefinition = {
  id: 'pedido_invalido',
  structure: {
    type: 'object',
    properties: {
      motivo: { type: 'string', title: 'Motivo' },
      valor: { type: 'number' },
      urgente: { type: 'boolean', title: 'Urgente' },
      em: { type: 'string', format: 'date' },
      origem: { type: 'string', enum: ['site', 'loja'] },
    },
    required: ['motivo'],
  },
};

/** Um erro com estrutura, outro sem, e uma definição reutilizável do primeiro. */
export const SAMPLE_DECLARATIONS: Declarations = {
  itemDefinitions: [ORDER_ITEM],
  errors: [
    {
      id: 'e-pedido',
      name: 'Pedido inválido',
      errorCode: 'PED_INVALIDO',
      structureRef: 'pedido_invalido',
    },
    { id: 'e-estoque', name: 'Sem estoque', errorCode: 'SEM_ESTOQUE' },
  ],
  escalations: [],
  signals: [],
  messages: [],
  correlationProperties: [],
  correlationKeys: [],
  correlationSubscriptions: [],
  eventDefinitions: [{ id: 'r-1', type: 'error', errorRef: 'e-pedido' }],
  interfaces: [],
  supportedInterfaceRefs: [],
  endPoints: [],
  serviceContracts: [],
};

/** Os erros do exemplo, mais uma escalação, um sinal e uma mensagem com estrutura e uma reutilizável de cada. */
export const EVENT_DECLARATIONS: Declarations = {
  ...SAMPLE_DECLARATIONS,
  escalations: [
    {
      id: 'x-atraso',
      name: 'Atraso',
      escalationCode: 'ATRASO',
      structureRef: 'pedido_invalido',
    },
  ],
  signals: [
    { id: 's-pago', name: 'pedido-pago', structureRef: 'pedido_invalido' },
  ],
  messages: [
    { id: 'm-pedido', name: 'pedido.recebido', itemRef: 'pedido_invalido' },
  ],
  eventDefinitions: [
    ...SAMPLE_DECLARATIONS.eventDefinitions,
    { id: 'r-atraso', type: 'escalation', escalationRef: 'x-atraso' },
    { id: 'r-pago', type: 'signal', signalRef: 's-pago' },
    { id: 'r-pedido', type: 'message', messageRef: 'm-pedido' },
  ],
};

/** Duas mensagens com estrutura e uma sem, uma propriedade tirada da primeira e a chave que ela forma. */
export const CORRELATION_DECLARATIONS: Declarations = {
  ...SAMPLE_DECLARATIONS,
  itemDefinitions: [
    ORDER_ITEM,
    {
      id: 'pagamento',
      structure: {
        type: 'object',
        properties: { valor: { type: 'number', title: 'Valor pago' } },
      },
    },
  ],
  messages: [
    { id: 'm-pedido', name: 'pedido.recebido', itemRef: ORDER_ITEM.id },
    { id: 'm-pago', name: 'pedido.pago', itemRef: 'pagamento' },
    { id: 'm-aviso', name: 'aviso' },
  ],
  correlationProperties: [
    {
      id: 'p-valor',
      name: 'Valor do pedido',
      type: 'number',
      retrievalExpressions: [
        { id: 'x-1', messageRef: 'm-pedido', messagePath: 'mensagem.valor' },
      ],
    },
  ],
  correlationKeys: [
    { id: 'k-pedido', name: 'Pedido', correlationPropertyRefs: ['p-valor'] },
  ],
};

/**
 * O pedido e a resposta de um serviço, outra mensagem solta e duas interfaces: a de estoque, que o processo também
 * oferece, com uma operação que responde e outra que não, e a de cobrança.
 */
export const SERVICE_DECLARATIONS: Declarations = {
  ...SAMPLE_DECLARATIONS,
  messages: [
    { id: 'm-pedido', name: 'pedido.recebido', itemRef: ORDER_ITEM.id },
    { id: 'm-reserva', name: 'estoque.reservado' },
    { id: 'm-aviso', name: 'aviso' },
  ],
  interfaces: [
    {
      id: 'i-estoque',
      name: 'Estoque',
      operations: [
        {
          id: 'o-reservar',
          name: 'Reservar itens',
          inMessageRef: 'm-pedido',
          outMessageRef: 'm-reserva',
          errorRefs: ['e-estoque'],
        },
        {
          id: 'o-avisar',
          name: 'Avisar o depósito',
          inMessageRef: 'm-aviso',
          errorRefs: [],
        },
      ],
    },
    {
      id: 'i-cobranca',
      name: 'Cobrança',
      operations: [
        {
          id: 'o-cobrar',
          name: 'Cobrar o pedido',
          inMessageRef: 'm-pedido',
          errorRefs: [],
        },
      ],
    },
  ],
  supportedInterfaceRefs: ['i-estoque'],
  endPoints: [],
  serviceContracts: [],
};

/** As mesmas mensagens, com duas chaves: a do pedido, que o processo calcula pelos dados, e a do cliente, da mensagem. */
export const SUBSCRIBED_DECLARATIONS: Declarations = {
  ...CORRELATION_DECLARATIONS,
  correlationProperties: [
    ...CORRELATION_DECLARATIONS.correlationProperties,
    {
      id: 'p-motivo',
      name: 'Motivo do pedido',
      retrievalExpressions: [
        { id: 'x-2', messageRef: 'm-pedido', messagePath: 'mensagem.motivo' },
      ],
    },
  ],
  correlationKeys: [
    ...CORRELATION_DECLARATIONS.correlationKeys,
    { id: 'k-motivo', name: 'Motivo', correlationPropertyRefs: ['p-motivo'] },
  ],
  correlationSubscriptions: [
    {
      id: 'a-pedido',
      correlationKeyRef: 'k-pedido',
      bindings: [
        {
          id: 'b-valor',
          correlationPropertyRef: 'p-valor',
          dataPath: 'etapas.pedido.valor',
        },
      ],
    },
  ],
};
