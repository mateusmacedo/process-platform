import type { Graph, GraphEdge, GraphNode, Point } from '../../model/blocks';
import { type ItemRef, itemKey } from './item-ref';
import type { ItemOrigin, PendingItem } from './materialize';
import type { DataSources } from './offered-data';
import type { ProposalStep } from './proposal-steps';

/** O nível em montagem; os elementos existentes só são trocados por cópia, nunca alterados. */
export interface Assembly {
  nodes: GraphNode[];
  edges: GraphEdge[];
  readonly createdIds: Set<string>;
  readonly identities: Map<string, string>;
  readonly positions: Map<string, Point>;
  readonly pending: PendingItem[];
  readonly origins: ItemOrigin[];
  readonly createId: () => string;
  readonly sources: DataSources;
}

export interface AssemblyStage {
  readonly assembly: Assembly;
  readonly steps: readonly ProposalStep[];
}

export interface CreateAssemblyParams {
  readonly level: Graph | undefined;
  readonly createId: () => string;
  readonly identities?: ReadonlyMap<string, string>;
  readonly positions?: ReadonlyMap<string, Point>;
  readonly activityResult?: DataSources['activityResult'];
  readonly declarations?: DataSources['declarations'];
}

export function createAssembly({
  level,
  createId,
  identities,
  positions,
  activityResult,
  declarations,
}: CreateAssemblyParams): Assembly {
  return {
    nodes: [...(level?.nodes ?? [])],
    edges: [...(level?.edges ?? [])],
    createdIds: new Set(),
    identities: new Map(identities),
    positions: new Map(positions),
    pending: [],
    origins: [],
    createId,
    sources: { activityResult, declarations },
  };
}

interface KeyedIdentity {
  readonly assembly: Assembly;
  readonly key: string;
}

export function identityFor({ assembly, key }: KeyedIdentity): string {
  const known = assembly.identities.get(key);
  if (known !== undefined) {
    return known;
  }
  const created = assembly.createId();
  assembly.identities.set(key, created);
  return created;
}

interface Reference {
  readonly assembly: Assembly;
  readonly ref: ItemRef;
}

/** O identificador definitivo do item citado; o que a proposta não criou já é o do documento. */
export function resolvedId({ assembly, ref }: Reference): string {
  const own = ref.fieldId ?? ref.branchId ?? ref.nodeId;
  const node = assembly.identities.get(itemKey({ nodeId: ref.nodeId }));
  if (ref.fieldId === undefined && ref.branchId === undefined) {
    return node ?? own;
  }
  return assembly.identities.get(itemKey(ref)) ?? own;
}

interface NodeLookup {
  readonly assembly: Assembly;
  /** O identificador da proposta ou o do documento. */
  readonly nodeId: string;
}

export function findNode({
  assembly,
  nodeId,
}: NodeLookup): GraphNode | undefined {
  const id = resolvedId({ assembly, ref: { nodeId } });
  return assembly.nodes.find((node) => node.id === id);
}

interface NodeReplacement {
  readonly assembly: Assembly;
  readonly node: GraphNode;
}

export function replaceNode({ assembly, node }: NodeReplacement): void {
  assembly.nodes = assembly.nodes.map((current) =>
    current.id === node.id ? node : current,
  );
}

export function sameElements<T>(
  before: readonly T[],
  after: readonly T[],
): boolean {
  return (
    before.length === after.length &&
    before.every((element, index) => element === after[index])
  );
}
