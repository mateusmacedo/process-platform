import { collaborationChanges } from '../process-collaboration-diff';
import type { JsonObject } from './records';

type Items = ReadonlyMap<string, JsonObject>;

function recordOf(value: unknown): JsonObject {
  const isRecord =
    typeof value === 'object' && value !== null && !Array.isArray(value);
  return isRecord ? (value as JsonObject) : {};
}

function itemsOf({
  document,
  field,
}: {
  readonly document: JsonObject;
  readonly field: 'nodes' | 'edges';
}): Items {
  const graph = recordOf(document.graph);
  const list = Array.isArray(graph[field]) ? graph[field] : [];
  const items = new Map<string, JsonObject>();
  for (const entry of list) {
    const item = recordOf(entry);
    if (typeof item.id === 'string') {
      items.set(item.id, item);
    }
  }
  return items;
}

function sameJson(left: unknown, right: unknown): boolean {
  return JSON.stringify(left) === JSON.stringify(right);
}

function dataKeysThatDiffer({
  from,
  to,
}: {
  readonly from: JsonObject;
  readonly to: JsonObject;
}): string[] {
  const before = recordOf(from.data);
  const after = recordOf(to.data);
  const keys = new Set([...Object.keys(before), ...Object.keys(after)]);
  return [...keys].filter((key) => !sameJson(before[key], after[key]));
}

/** Os nomes do que mudou num bloco, como o serviço os dá: `tipo`, `título` e o nome de cada campo dos dados. */
function changedFields({
  from,
  to,
}: {
  readonly from: JsonObject;
  readonly to: JsonObject;
}): string[] {
  const fields: string[] = [];
  if (from.type !== to.type) {
    fields.push('tipo');
  }
  for (const key of dataKeysThatDiffer({ from, to })) {
    fields.push(key === 'label' ? 'título' : key);
  }
  return fields;
}

function nodeEntry({
  node,
  fields,
}: {
  readonly node: JsonObject;
  readonly fields: readonly string[];
}): JsonObject {
  const data = recordOf(node.data);
  return {
    nodeId: node.id,
    name: data.label,
    kindLabel: node.type,
    fields,
  };
}

interface Sides {
  readonly from: Items;
  readonly to: Items;
}

function nodeChanges({ from, to }: Sides): JsonObject {
  const added = [...to].filter(([id]) => !from.has(id));
  const removed = [...from].filter(([id]) => !to.has(id));
  const changed: JsonObject[] = [];
  for (const [id, after] of to) {
    const before = from.get(id);
    const fields =
      before === undefined ? [] : changedFields({ from: before, to: after });
    if (fields.length > 0) {
      changed.push(nodeEntry({ node: after, fields }));
    }
  }
  return {
    added: added.map(([, node]) => nodeEntry({ node, fields: [] })),
    removed: removed.map(([, node]) => nodeEntry({ node, fields: [] })),
    changed,
  };
}

function edgeChanges({ from, to }: Sides): JsonObject {
  const entry = (edge: JsonObject) => ({ edgeId: edge.id });
  return {
    added: [...to]
      .filter(([id]) => !from.has(id))
      .map(([, edge]) => entry(edge)),
    removed: [...from]
      .filter(([id]) => !to.has(id))
      .map(([, edge]) => entry(edge)),
    changed: [...to]
      .filter(([id, edge]) => {
        const before = from.get(id);
        return before !== undefined && !sameJson(before, edge);
      })
      .map(([, edge]) => entry(edge)),
  };
}

/** O que mudou do documento `from` para o `to`: blocos, ligações e colaboração, e nenhuma raia nem outra definição. */
export function revisionDiff({
  from,
  to,
}: {
  readonly from: JsonObject;
  readonly to: JsonObject;
}): JsonObject {
  const nodes = {
    from: itemsOf({ document: from, field: 'nodes' }),
    to: itemsOf({ document: to, field: 'nodes' }),
  };
  const edges = {
    from: itemsOf({ document: from, field: 'edges' }),
    to: itemsOf({ document: to, field: 'edges' }),
  };
  return {
    nodes: nodeChanges(nodes),
    edges: edgeChanges(edges),
    lanes: { added: [], removed: [], changed: [] },
    declarations: collaborationChanges({ from, to }),
  };
}
