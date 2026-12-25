/** As operações que a leitura da versão devolve, tiradas do desenho pela mesma ordem do serviço. */
import type { JsonObject } from './records';
import { CATALOG_INTERFACE, PLATFORM_INTERFACE } from './service-interfaces';

const PLATFORM_OPERATION = /^platform\.message\..+\.v1$/;
const RESERVED_OPERATION = /\.v\d+$/;
/** Os blocos em que a mensagem vale como operação da plataforma, e os que executam uma atividade. */
const MESSAGE_KINDS: ReadonlySet<unknown> = new Set([
  'send-message',
  'receive-task',
]);
const ACTIVITY_KINDS: ReadonlySet<unknown> = new Set([
  'automated-task',
  'send-message',
]);

function recordOf(value: unknown): JsonObject {
  const isRecord =
    typeof value === 'object' && value !== null && !Array.isArray(value);
  return isRecord ? (value as JsonObject) : {};
}

function recordsOf(value: unknown): readonly JsonObject[] {
  return Array.isArray(value) ? value.map(recordOf) : [];
}

function filled(value: unknown): string | undefined {
  return typeof value === 'string' && value !== '' ? value : undefined;
}

function messageOperation(messageRef: unknown): string | undefined {
  const id = filled(messageRef);
  return id === undefined ? undefined : `platform.message.${id}.v1`;
}

interface Choice {
  readonly chosen: unknown;
  /** A operação que vale quando ninguém escolheu. */
  readonly embedded: string | undefined;
}

interface InForce {
  readonly operationRef: string;
  readonly chosen: boolean;
}

/** A escolhida ou, sem escolha, a embutida; nenhuma sem as duas. */
function inForce({ chosen, embedded }: Choice): InForce | undefined {
  const ref = filled(chosen);
  const operationRef = ref ?? embedded;
  return operationRef === undefined
    ? undefined
    : { operationRef, chosen: ref !== undefined };
}

function ofNode({ type, data }: JsonObject): InForce | undefined {
  const { operationRef, messageRef, activityType } = recordOf(data);
  const activity = ACTIVITY_KINDS.has(type) ? filled(activityType) : undefined;
  const message = MESSAGE_KINDS.has(type)
    ? messageOperation(messageRef)
    : undefined;
  return inForce({ chosen: operationRef, embedded: message ?? activity });
}

interface InDeclarations {
  readonly declarations: JsonObject;
}

interface NodeReading extends InDeclarations {
  readonly node: JsonObject;
}

/** As definições de mensagem do evento: as contidas nele e as reutilizáveis que ele refere. */
function messageDefinitions(params: NodeReading): readonly JsonObject[] {
  const { eventDefinitions, eventDefinitionRefs } = recordOf(params.node.data);
  const refs: ReadonlySet<unknown> = new Set(
    Array.isArray(eventDefinitionRefs) ? eventDefinitionRefs : [],
  );
  const reused = recordsOf(params.declarations.eventDefinitions).filter(
    ({ id }) => refs.has(id),
  );
  return [...recordsOf(eventDefinitions), ...reused].filter(
    ({ type }) => type === 'message',
  );
}

interface OperationOwner extends InDeclarations {
  readonly operationRef: string;
}

/** A interface da operação; nenhuma quando o processo não a declara. */
function interfaceOf(params: OperationOwner): string | undefined {
  const { operationRef, declarations } = params;
  if (PLATFORM_OPERATION.test(operationRef)) {
    return PLATFORM_INTERFACE;
  }
  if (RESERVED_OPERATION.test(operationRef)) {
    return CATALOG_INTERFACE;
  }
  const owner = recordsOf(declarations.interfaces).find(({ operations }) =>
    recordsOf(operations).some(({ id }) => id === operationRef),
  );
  return filled(owner?.id);
}

/** O que vale no bloco, com `definitionId` nulo, e em cada definição de mensagem dele. */
function ofBlock({ node, declarations }: NodeReading): readonly JsonObject[] {
  const candidates = [
    { definitionId: null, used: ofNode(node) },
    ...messageDefinitions({ node, declarations }).map((definition) => ({
      definitionId: definition.id,
      used: inForce({
        chosen: definition.operationRef,
        embedded: messageOperation(definition.messageRef),
      }),
    })),
  ];
  return candidates.flatMap(({ definitionId, used }) => {
    const interfaceRef =
      used && interfaceOf({ operationRef: used.operationRef, declarations });
    return interfaceRef === undefined
      ? []
      : [{ nodeId: node.id, definitionId, interfaceRef, ...used }];
  });
}

interface LevelReading extends InDeclarations {
  readonly graph: JsonObject;
  /** Os ids dos subprocessos até o nível. */
  readonly path: readonly string[];
}

function ofLevel(params: LevelReading): readonly JsonObject[] {
  const { graph, declarations, path } = params;
  return recordsOf(graph.nodes).flatMap((node) => [
    ...ofBlock({ node, declarations }).map((used) => ({ path, ...used })),
    ...ofLevel({
      graph: recordOf(recordOf(node.data).process),
      declarations,
      path: [...path, String(node.id)],
    }),
  ]);
}

/** A operação que vale em cada bloco e em cada definição de mensagem do desenho, inclusive nos subprocessos. */
export function operationsInUse(document: JsonObject): readonly JsonObject[] {
  return ofLevel({
    graph: recordOf(document.graph),
    declarations: recordOf(document.declarations),
    path: [],
  });
}
