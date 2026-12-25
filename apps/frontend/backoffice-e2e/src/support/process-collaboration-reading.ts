import type { JsonObject } from './process-service/records';

/** O que o serviço simulado lê da colaboração gravada num documento de processo. */
export interface CollaborationReading {
  /** O que a colaboração diz de si, sem os participantes nem os fluxos. */
  readonly own: JsonObject;
  readonly participants: readonly JsonObject[];
  readonly messageFlows: readonly JsonObject[];
}

function recordOf(value: unknown): JsonObject {
  const isRecord =
    typeof value === 'object' && value !== null && !Array.isArray(value);
  return isRecord ? (value as JsonObject) : {};
}

function recordsOf(value: unknown): readonly JsonObject[] {
  return Array.isArray(value) ? value.map(recordOf) : [];
}

/** A colaboração do documento; sem ela, tudo vazio. */
export function readCollaboration(document: JsonObject): CollaborationReading {
  const { collaboration } = recordOf(document.declarations);
  const { participants, messageFlows, ...own } = recordOf(collaboration);
  return {
    own,
    participants: recordsOf(participants),
    messageFlows: recordsOf(messageFlows),
  };
}
