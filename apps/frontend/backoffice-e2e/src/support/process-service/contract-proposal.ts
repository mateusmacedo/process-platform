/** A proposta de definições de um contrato, com os ids provisórios que o serviço dá. */
import type {
  SampleField,
  SampleHttpCall,
  SampleOperation,
} from './contract-samples';
import type { JsonObject } from './records';

/** De onde veio a proposta: o formato, o título e a versão do arquivo. */
export interface ContractSource {
  readonly format: 'openapi' | 'swagger' | 'postman' | 'wsdl' | 'json-example';
  readonly title: string;
  readonly version: string | null;
}

interface NumberedOperation {
  readonly operation: SampleOperation;
  readonly number: number;
}

function structureOf(properties: JsonObject): JsonObject {
  return { type: 'object', properties };
}

function schemasOf(request: Readonly<Record<string, SampleField>>): JsonObject {
  const schemas: Record<string, unknown> = {};
  for (const [name, field] of Object.entries(request)) {
    schemas[name] = field.schema;
  }
  return schemas;
}

function itemsOf({ operation, number }: NumberedOperation): JsonObject[] {
  return [
    {
      id: `item-in-${number}`,
      structure: structureOf(schemasOf(operation.request)),
    },
    {
      id: `item-out-${number}`,
      structure: structureOf(operation.response),
    },
  ];
}

function messagesOf({ operation, number }: NumberedOperation): JsonObject[] {
  return [
    {
      id: `message-in-${number}`,
      name: `${operation.name}: pedido`,
      itemRef: `item-in-${number}`,
    },
    {
      id: `message-out-${number}`,
      name: `${operation.name}: resposta`,
      itemRef: `item-out-${number}`,
    },
  ];
}

function errorIdOf({ operation, number }: NumberedOperation): string | null {
  const { failure } = operation;
  return failure === undefined ? null : `error-${number}-${failure.key}`;
}

function errorsOf(numbered: NumberedOperation): JsonObject[] {
  const { failure } = numbered.operation;
  if (failure === undefined) {
    return [];
  }
  const { name, errorCode } = failure;
  return [{ id: errorIdOf(numbered), name, errorCode }];
}

function operationOf(numbered: NumberedOperation): JsonObject {
  const { operation, number } = numbered;
  const errorId = errorIdOf(numbered);
  return {
    id: `operation-${number}`,
    name: operation.name,
    inMessageRef: `message-in-${number}`,
    outMessageRef: `message-out-${number}`,
    errorRefs: errorId === null ? [] : [errorId],
    implementationRef: `binding-${number}`,
  };
}

function bindingOf(numbered: NumberedOperation): JsonObject {
  const { operation, number } = numbered;
  const { sourceKey, call, failure } = operation;
  const faults =
    failure === undefined
      ? []
      : [{ errorRef: errorIdOf(numbered), ...failure.place }];
  const transport =
    call.transport === 'http'
      ? { http: httpOf({ operation, call, faults }) }
      : { soap: { ...call.binding, faults } };
  return {
    id: `binding-${number}`,
    sourceKey,
    transport: call.transport,
    ...transport,
  };
}

interface HttpParts {
  readonly operation: SampleOperation;
  readonly call: SampleHttpCall;
  readonly faults: readonly JsonObject[];
}

function httpOf({ operation, call, faults }: HttpParts): JsonObject {
  const { method, path, contentType } = call;
  const input = Object.entries(operation.request).map(([field, place]) => ({
    field,
    in: place.in,
    name: field,
  }));
  const output = Object.keys(operation.response).map((field) => ({
    field,
    name: field,
  }));
  return {
    method,
    path,
    ...(contentType === undefined ? {} : { contentType }),
    input,
    output,
    faults,
  };
}

export interface ChosenOperations {
  readonly source: ContractSource;
  readonly operations: readonly SampleOperation[];
}

/** A origem como o documento a guarda: o serviço omite a versão que o arquivo não diz. */
function storedSource({ version, ...source }: ContractSource): JsonObject {
  return version === null ? source : { ...source, version };
}

/** As definições das operações escolhidas, com o ponto de acesso ainda sem conexão, que se escolhe na tela. */
export function proposalOf({
  source,
  operations,
}: ChosenOperations): JsonObject {
  const numbered = operations.map((operation, index) => ({
    operation,
    number: index + 1,
  }));
  return {
    itemDefinitions: numbered.flatMap(itemsOf),
    messages: numbered.flatMap(messagesOf),
    errors: numbered.flatMap(errorsOf),
    interfaces: [
      {
        id: 'interface',
        name: source.title,
        implementationRef: 'contract',
        operations: numbered.map(operationOf),
      },
    ],
    endPoints: [{ id: 'endpoint', name: source.title }],
    serviceContracts: [
      {
        id: 'contract',
        name: source.title,
        source: storedSource(source),
        endPointRef: 'endpoint',
        bindings: numbered.map(bindingOf),
      },
    ],
  };
}
