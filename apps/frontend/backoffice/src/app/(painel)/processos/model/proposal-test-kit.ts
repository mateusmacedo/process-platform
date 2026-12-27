/** A proposta de contrato como o serviço a devolve, com os ids curtos dela. */
import { type Declarations, EMPTY_DECLARATIONS } from './declarations';
import type { HttpServiceBinding } from './service-contracts';

export interface ProposedOperation {
  readonly sourceKey: string;
  readonly name: string;
  readonly path: string;
  /** Os campos de texto do pedido. */
  readonly fields: readonly string[];
}

export const RESERVE_OPERATION: ProposedOperation = {
  sourceKey: 'POST /reservas',
  name: 'Reservar',
  path: '/reservas',
  fields: ['codigo'],
};

export const LIST_OPERATION: ProposedOperation = {
  sourceKey: 'GET /produtos',
  name: 'Listar',
  path: '/produtos',
  fields: [],
};

function binding(
  operation: ProposedOperation,
  position: number,
): HttpServiceBinding {
  return {
    id: `binding-${position}`,
    sourceKey: operation.sourceKey,
    transport: 'http',
    http: {
      method: 'POST',
      path: operation.path,
      input: operation.fields.map((field) => ({
        field,
        in: 'body',
        name: field,
      })),
      output: [],
      faults: [{ errorRef: `error-${position}`, status: 409 }],
    },
  };
}

export function proposalOf(
  ...operations: readonly ProposedOperation[]
): Declarations {
  const numbered = operations.map((operation, index) => ({
    operation,
    position: index + 1,
  }));
  return {
    ...EMPTY_DECLARATIONS,
    itemDefinitions: numbered.map(({ operation, position }) => ({
      id: `item-${position}`,
      structure: {
        type: 'object',
        properties: Object.fromEntries(
          operation.fields.map((field) => [field, { type: 'string' as const }]),
        ),
      },
    })),
    messages: numbered.map(({ operation, position }) => ({
      id: `message-${position}`,
      name: `${operation.name}: pedido`,
      itemRef: `item-${position}`,
    })),
    errors: numbered.map(({ operation, position }) => ({
      id: `error-${position}`,
      name: `${operation.name}: conflito`,
      errorCode: `${operation.name.toLowerCase()}_409`,
    })),
    interfaces: [
      {
        id: 'interface',
        name: 'Estoque',
        implementationRef: 'contract',
        operations: numbered.map(({ operation, position }) => ({
          id: `operation-${position}`,
          name: operation.name,
          implementationRef: `binding-${position}`,
          inMessageRef: `message-${position}`,
          errorRefs: [`error-${position}`],
        })),
      },
    ],
    endPoints: [{ id: 'endpoint' }],
    serviceContracts: [
      {
        id: 'contract',
        name: 'Estoque',
        source: { format: 'openapi', title: 'Estoque', version: '1' },
        endPointRef: 'endpoint',
        bindings: numbered.map(({ operation, position }) =>
          binding(operation, position),
        ),
      },
    ],
  };
}

export function sequence(prefix: string): () => string {
  let count = 0;
  return () => {
    count += 1;
    return `${prefix}-${count}`;
  };
}
