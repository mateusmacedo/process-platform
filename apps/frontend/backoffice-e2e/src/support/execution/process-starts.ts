/** Os Inícios de um desenho publicado, com o que começa cada um, como o `process` os lê para o `board` e o `run`. */
import type { ProcessStartRecord } from '../board-service/execution-port';
import type { EventStartKind } from '../board-service/records';
import type { JsonObject } from './records';
import { type GraphNode, graphOf, recordsOf, textOf } from './step-graph';

const EVENT_KINDS: readonly EventStartKind[] = ['timer', 'signal', 'message'];

interface Declared {
  /** A lista das declarações em que o nome mora. */
  readonly list: string;
  /** O campo da definição que aponta para ele. */
  readonly ref: string;
}

const DECLARED: Readonly<Partial<Record<EventStartKind, Declared>>> = {
  signal: { list: 'signals', ref: 'signalRef' },
  message: { list: 'messages', ref: 'messageRef' },
};

interface DefinitionAt {
  readonly document: JsonObject;
  readonly definition: JsonObject;
  readonly kind: EventStartKind;
}

/** O nome do sinal ou da mensagem que a definição cita; o tempo não tem. */
function eventNameOf({
  document,
  definition,
  kind,
}: DefinitionAt): string | undefined {
  const declared = DECLARED[kind];
  if (declared === undefined) {
    return undefined;
  }
  const declarations = (document.declarations ?? {}) as JsonObject;
  const found = recordsOf(declarations[declared.list]).find(
    ({ id }) => id === definition[declared.ref],
  );
  if (found === undefined) {
    throw new Error(
      `Um Início do desenho do e2e cita um evento que ele não declara: ${String(definition[declared.ref])}.`,
    );
  }
  return textOf(found.name);
}

interface StartAt {
  readonly document: JsonObject;
  readonly node: GraphNode;
}

function startOf({ document, node }: StartAt): ProcessStartRecord {
  const base = { nodeId: node.id, name: textOf(node.data.label) };
  const definition = recordsOf(node.data.eventDefinitions).at(0);
  const kind = EVENT_KINDS.find((candidate) => candidate === definition?.type);
  if (definition === undefined || kind === undefined) {
    return { ...base, kind: 'none' };
  }
  const eventName = eventNameOf({ document, definition, kind });
  return { ...base, kind, ...(eventName === undefined ? {} : { eventName }) };
}

/**
 * Os Inícios do canvas principal, na ordem do desenho.
 *
 * NOTE: a definição reutilizável, citada em `eventDefinitionRefs`, não é lida, como na escuta de sinais.
 */
export function startsOfDocument(
  document: JsonObject,
): readonly ProcessStartRecord[] {
  return graphOf(document.graph)
    .nodes.filter(({ type }) => type === 'start')
    .map((node) => startOf({ document, node }));
}
