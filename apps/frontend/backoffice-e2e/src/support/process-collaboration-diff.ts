import {
  type CollaborationReading,
  readCollaboration,
} from './process-collaboration-reading';
import type { JsonObject } from './process-service/records';

interface ComparedElement {
  readonly element: JsonObject;
  readonly kindLabel: string;
}

type ComparedElements = ReadonlyMap<string, ComparedElement>;

const ID_ONLY = 1;

/** A colaboração só entra na comparação quando diz algo além do id, como no serviço. */
function describesItself({ own }: CollaborationReading): boolean {
  return Object.keys(own).length > ID_ONLY;
}

function elementsOf(document: JsonObject): ComparedElements {
  const reading = readCollaboration(document);
  const compared: ComparedElement[] = [];
  if (describesItself(reading)) {
    compared.push({ element: reading.own, kindLabel: 'Colaboração' });
  }
  for (const element of reading.participants) {
    compared.push({ element, kindLabel: 'Participante' });
  }
  for (const element of reading.messageFlows) {
    compared.push({ element, kindLabel: 'Fluxo de mensagem' });
  }
  return new Map(compared.map((item) => [String(item.element.id), item]));
}

/** A definição que mudou, com o id no lugar do nome que falta, como o serviço a devolve. */
function entryOf({ element, kindLabel }: ComparedElement): JsonObject {
  const declarationId = String(element.id);
  const name = typeof element.name === 'string' ? element.name.trim() : '';
  return { declarationId, name: name || declarationId, kindLabel };
}

export interface CollaborationSides {
  readonly from: JsonObject;
  readonly to: JsonObject;
}

/** Os participantes, os fluxos e a colaboração que entraram, saíram ou mudaram do documento `from` para o `to`. */
export function collaborationChanges({
  from,
  to,
}: CollaborationSides): JsonObject {
  const before = elementsOf(from);
  const after = elementsOf(to);
  const added = [...after].filter(([id]) => !before.has(id));
  const removed = [...before].filter(([id]) => !after.has(id));
  const changed = [...after].filter(([id, { element }]) => {
    const old = before.get(id)?.element;
    return old !== undefined && JSON.stringify(old) !== JSON.stringify(element);
  });
  return {
    added: added.map(([, item]) => entryOf(item)),
    removed: removed.map(([, item]) => entryOf(item)),
    changed: changed.map(([, item]) => entryOf(item)),
  };
}
