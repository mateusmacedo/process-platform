/** Os contratos importados de exemplo, um HTTP e um SOAP, no formato do documento. */
import type { ActivityType } from '@/shared/api/activity-type-contract';

import { type Declarations, EMPTY_DECLARATIONS } from './declarations';
import type { ServiceContract } from './service-contracts';

export const HTTP_CONTRACT: ServiceContract = {
  id: 'Contract_estoque',
  name: 'API de estoque',
  source: { format: 'openapi', title: 'Estoque', version: '2.3.0' },
  endPointRef: 'EndPoint_estoque',
  bindings: [
    {
      id: 'Binding_reservar',
      sourceKey: 'POST /produtos/{codigo}/reservas',
      transport: 'http',
      http: {
        method: 'POST',
        path: '/produtos/{codigo}/reservas',
        contentType: 'application/json',
        input: [
          { field: 'codigo', in: 'path', name: 'codigo' },
          { field: 'deposito', in: 'query', name: 'warehouse-id' },
          { field: 'quantidade', in: 'body', name: 'quantity' },
        ],
        output: [{ field: 'reserva', name: 'reservationId' }],
        faults: [{ errorRef: 'Error_reservar409', status: 409 }],
      },
    },
    {
      id: 'Binding_listar',
      sourceKey: 'GET /produtos',
      transport: 'http',
      http: {
        method: 'GET',
        path: '/produtos',
        input: [],
        output: [{ field: 'produtos', name: '' }],
        faults: [],
      },
    },
  ],
};

export const SOAP_CONTRACT: ServiceContract = {
  id: 'Contract_saldo',
  name: 'Saldo',
  source: { format: 'wsdl' },
  endPointRef: 'EndPoint_saldo',
  bindings: [
    {
      id: 'Binding_saldo',
      sourceKey: 'SaldoPort.ConsultarSaldo',
      transport: 'soap',
      soap: {
        version: '1.1',
        action: 'urn:estoque/ConsultarSaldo',
        input: {
          element: { name: 'ConsultarSaldo', namespace: 'urn:estoque' },
          parts: [{ path: 'codigo', name: 'Codigo' }],
        },
        output: {
          element: { name: 'ConsultarSaldoResponse' },
          parts: [{ path: 'saldo', name: 'Saldo' }],
        },
        faults: [
          {
            errorRef: 'Error_inexistente',
            element: { name: 'ProdutoInexistente' },
          },
        ],
      },
    },
    {
      id: 'Binding_avisar',
      sourceKey: 'SaldoPort.Avisar',
      transport: 'soap',
      soap: {
        version: '1.2',
        input: { element: { name: 'Avisar' }, parts: [] },
        faults: [],
      },
    },
  ],
};

export const CONTRACT_DECLARATIONS: Declarations = {
  ...EMPTY_DECLARATIONS,
  endPoints: [
    { id: 'EndPoint_estoque', name: 'Estoque', connectionId: 'con-7f3a' },
    { id: 'EndPoint_saldo' },
  ],
  interfaces: [
    {
      id: 'Interface_estoque',
      name: 'Estoque',
      implementationRef: 'Contract_estoque',
      operations: [
        {
          id: 'Operation_reservar',
          name: 'Reservar produto',
          implementationRef: 'Binding_reservar',
          inMessageRef: 'Message_entrada',
          errorRefs: [],
        },
      ],
    },
  ],
  serviceContracts: [HTTP_CONTRACT, SOAP_CONTRACT],
};

function guidedActivity(name: string): ActivityType {
  return {
    name,
    version: 1,
    title: `Chamar ${name}`,
    description: '',
    category: 'request',
    connectionType: 'http',
    input: [],
    output: [],
    contract: 'operation',
  };
}

export const HTTP_GUIDED = guidedActivity('http.operation');
export const SOAP_GUIDED = guidedActivity('soap.call');

export const COMMON_ACTIVITY: ActivityType = {
  name: 'http.request',
  version: 1,
  title: 'Chamar HTTP',
  description: '',
  category: 'request',
  connectionType: 'http',
  input: [],
  output: [],
};

/** A operação de reservar com as mensagens dela: campos simples, um objeto e listas. */
export const GUIDED_DECLARATIONS: Declarations = {
  ...CONTRACT_DECLARATIONS,
  itemDefinitions: [
    {
      id: 'i-entrada',
      structure: {
        type: 'object',
        properties: {
          codigo: { type: 'string', title: 'Código' },
          quantidade: { type: 'number' },
          urgente: { type: 'boolean' },
          entrega: { type: 'string', format: 'date' },
          canal: { type: 'string', enum: ['loja', 'site'] },
          cliente: {
            type: 'object',
            properties: { nome: { type: 'string' } },
          },
          itens: {
            type: 'array',
            items: {
              type: 'object',
              properties: { sku: { type: 'string' } },
            },
          },
        },
        required: ['codigo', 'itens'],
      },
    },
    {
      id: 'i-saida',
      structure: {
        type: 'object',
        properties: {
          reserva: { type: 'string', title: 'Reserva' },
          cliente: {
            type: 'object',
            title: 'Cliente',
            properties: { nome: { type: 'string', title: 'Nome' } },
          },
          marcas: { type: 'array', items: { type: 'string' } },
          aceites: { type: 'array', items: { type: 'boolean' } },
          linhas: {
            type: 'array',
            items: {
              type: 'object',
              properties: { sku: { type: 'string' } },
            },
          },
          grupos: {
            type: 'array',
            items: {
              type: 'object',
              properties: {
                itens: { type: 'array', items: { type: 'string' } },
              },
            },
          },
        },
      },
    },
  ],
  messages: [
    { id: 'Message_entrada', name: 'Pedido', itemRef: 'i-entrada' },
    { id: 'Message_saida', name: 'Resposta', itemRef: 'i-saida' },
  ],
  interfaces: [
    {
      id: 'Interface_estoque',
      name: 'Estoque',
      implementationRef: 'Contract_estoque',
      operations: [
        {
          id: 'Operation_reservar',
          name: 'Reservar produto',
          implementationRef: 'Binding_reservar',
          inMessageRef: 'Message_entrada',
          outMessageRef: 'Message_saida',
          errorRefs: [],
        },
        {
          id: 'Operation_saldo',
          name: 'Consultar saldo',
          implementationRef: 'Binding_saldo',
          inMessageRef: 'Message_entrada',
          errorRefs: [],
        },
        {
          id: 'Operation_manual',
          name: 'Escrita à mão',
          inMessageRef: 'Message_entrada',
          errorRefs: [],
        },
      ],
    },
  ],
};
