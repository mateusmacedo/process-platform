/**
 * Edição das definições do processo: itens de dados, erros e definições reutilizáveis, sempre devolvendo uma cópia, e
 * onde cada uma é usada, para a remoção ser recusada com o motivo.
 */
import { blockName } from './block-specs';
import type { Graph, GraphNode } from './blocks';
import type {
  Declarations,
  ErrorDeclaration,
  EventDefinition,
  ItemDefinition,
} from './declarations';

interface NumberedParams {
  readonly base: string;
  readonly taken: ReadonlySet<string>;
}

/** O primeiro `<base>_N` livre, a partir de 1. */
export function numberedName({ base, taken }: NumberedParams): string {
  for (let count = 1; ; count += 1) {
    const candidate = `${base}_${count}`;
    if (!taken.has(candidate)) {
      return candidate;
    }
  }
}

interface NamedNode {
  readonly node: GraphNode;
  /** O nome do bloco, precedido pelos nomes dos subprocessos até ele. */
  readonly name: string;
}

/** Todos os nós, inclusive os de dentro dos subprocessos. */
function namedNodes(graph: Graph, prefix = ''): NamedNode[] {
  const nodes: NamedNode[] = [];
  for (const node of graph.nodes) {
    const name = `${prefix}${blockName(node)}`;
    nodes.push({ node, name });
    if (node.data.process !== undefined) {
      nodes.push(...namedNodes(node.data.process, `${name} › `));
    }
  }
  return nodes;
}

export interface UsageParams {
  readonly graph: Graph;
  readonly declarations: Declarations;
}

/** Os ids de todas as definições, inclusive as contidas nos blocos: no documento inteiro, o id não se repete. */
export function declarationIds({ graph, declarations }: UsageParams) {
  const ids = new Set<string>();
  for (const item of declarations.itemDefinitions) {
    ids.add(item.id);
  }
  for (const error of declarations.errors) {
    ids.add(error.id);
  }
  for (const definition of declarations.eventDefinitions) {
    ids.add(definition.id);
  }
  for (const { node } of namedNodes(graph)) {
    for (const definition of node.data.eventDefinitions ?? []) {
      ids.add(definition.id);
    }
  }
  return ids;
}

export interface ItemUsageParams {
  readonly declarations: Declarations;
  readonly itemId: string;
}

export function itemUsage({ declarations, itemId }: ItemUsageParams): string[] {
  return declarations.errors
    .filter((error) => error.structureRef === itemId)
    .map((error) => `erro "${error.name}"`);
}

export interface ErrorUsageParams extends UsageParams {
  readonly errorId: string;
}

export function errorUsage(params: ErrorUsageParams): string[] {
  const { graph, declarations, errorId } = params;
  const usage = declarations.eventDefinitions
    .filter((definition) => definition.errorRef === errorId)
    .map(() => 'uma definição reutilizável');
  for (const { node, name } of namedNodes(graph)) {
    const definitions = node.data.eventDefinitions ?? [];
    if (definitions.some((definition) => definition.errorRef === errorId)) {
      usage.push(`bloco "${name}"`);
    }
  }
  return usage;
}

export interface DefinitionUsageParams {
  readonly graph: Graph;
  readonly definitionId: string;
}

export function definitionUsage({
  graph,
  definitionId,
}: DefinitionUsageParams): string[] {
  return namedNodes(graph)
    .filter(({ node }) => node.data.eventDefinitionRefs?.includes(definitionId))
    .map(({ name }) => `bloco "${name}"`);
}

/** Um item de dados novo, com um id legível que o processo não usa. */
export function addItem(params: UsageParams): Declarations {
  const { declarations } = params;
  const id = numberedName({
    base: 'estrutura',
    taken: declarationIds(params),
  });
  return {
    ...declarations,
    itemDefinitions: [...declarations.itemDefinitions, { id }],
  };
}

interface ReplaceParams<T> {
  readonly items: readonly T[];
  readonly id: string;
  readonly change: (item: T) => T;
}

function replaceById<T extends { readonly id: string }>(
  params: ReplaceParams<T>,
): T[] {
  const { items, id, change } = params;
  return items.map((item) => (item.id === id ? change(item) : item));
}

export interface ChangeItemParams {
  readonly declarations: Declarations;
  readonly id: string;
  readonly change: (item: ItemDefinition) => ItemDefinition;
}

export function changeItem(params: ChangeItemParams): Declarations {
  const { declarations, id, change } = params;
  const items = declarations.itemDefinitions;
  return {
    ...declarations,
    itemDefinitions: replaceById({ items, id, change }),
  };
}

export interface RenameItemParams {
  readonly declarations: Declarations;
  readonly from: string;
  readonly to: string;
}

/** Troca o id do item e o `structureRef` dos erros que apontam para ele. */
export function renameItem({
  declarations,
  from,
  to,
}: RenameItemParams): Declarations {
  const renamed = changeItem({
    declarations,
    id: from,
    change: (item) => ({ ...item, id: to }),
  });
  return {
    ...renamed,
    errors: renamed.errors.map((error) =>
      error.structureRef === from ? { ...error, structureRef: to } : error,
    ),
  };
}

export interface RemoveParams {
  readonly declarations: Declarations;
  readonly id: string;
}

export function removeItem({ declarations, id }: RemoveParams): Declarations {
  return {
    ...declarations,
    itemDefinitions: declarations.itemDefinitions.filter(
      (item) => item.id !== id,
    ),
  };
}

export interface NewErrorParams {
  readonly declarations: Declarations;
  readonly id: string;
}

/** Um erro novo, com o nome e o código sugeridos que nenhum outro usa. */
export function addError({ declarations, id }: NewErrorParams): Declarations {
  const names = new Set(declarations.errors.map((error) => error.name));
  const codes = new Set(
    declarations.errors.map((error) => error.errorCode ?? ''),
  );
  const name = numberedName({ base: 'erro', taken: names });
  const errorCode = numberedName({ base: 'ERRO', taken: codes });
  return {
    ...declarations,
    errors: [...declarations.errors, { id, name, errorCode }],
  };
}

export interface ChangeErrorParams {
  readonly declarations: Declarations;
  readonly id: string;
  readonly change: (error: ErrorDeclaration) => ErrorDeclaration;
}

export function changeError(params: ChangeErrorParams): Declarations {
  const { declarations, id, change } = params;
  const errors = declarations.errors;
  return {
    ...declarations,
    errors: replaceById({ items: errors, id, change }),
  };
}

export function removeError({ declarations, id }: RemoveParams): Declarations {
  return {
    ...declarations,
    errors: declarations.errors.filter((error) => error.id !== id),
  };
}

/** Uma definição reutilizável de erro, que começa valendo para qualquer erro. */
export function addReusableDefinition({
  declarations,
  id,
}: NewErrorParams): Declarations {
  return {
    ...declarations,
    eventDefinitions: [...declarations.eventDefinitions, { id, type: 'error' }],
  };
}

export interface ChangeDefinitionParams {
  readonly declarations: Declarations;
  readonly id: string;
  readonly change: (definition: EventDefinition) => EventDefinition;
}

export function changeReusableDefinition(
  params: ChangeDefinitionParams,
): Declarations {
  const { declarations, id, change } = params;
  const items = declarations.eventDefinitions;
  return {
    ...declarations,
    eventDefinitions: replaceById({ items, id, change }),
  };
}

export function removeReusableDefinition({
  declarations,
  id,
}: RemoveParams): Declarations {
  return {
    ...declarations,
    eventDefinitions: declarations.eventDefinitions.filter(
      (definition) => definition.id !== id,
    ),
  };
}
