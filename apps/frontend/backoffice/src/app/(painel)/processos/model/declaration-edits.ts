/**
 * Edição das definições do processo: itens de dados, erros, escalações, sinais, mensagens e definições reutilizáveis,
 * sempre devolvendo uma cópia, e onde cada uma é usada, para a remoção ser recusada com o motivo.
 */
import { blockName } from './block-specs';
import type { Graph, GraphEdge, GraphNode } from './blocks';
import { collaborationIds } from './collaboration';
import {
  correlationIds,
  messageUsage,
  structureUsage,
  withRenamedStructure,
} from './correlation';
import type {
  Declarations,
  EventDeclaration,
  EventDefinition,
  EventDefinitionType,
  ItemDefinition,
} from './declarations';
import {
  type CodeMember,
  declaredOfType,
  definitionRef,
  EVENT_DEFINITION_TYPES,
  EVENT_TYPE_SPECS,
  structureRefOf,
} from './event-types';
import { interfaceIds, operationsUsing } from './interfaces';
import { contractIds } from './service-contracts';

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

export interface NamedNode {
  readonly node: GraphNode;
  /** O nome do bloco, precedido pelos nomes dos subprocessos até ele. */
  readonly name: string;
}

/** Todos os nós, inclusive os de dentro dos subprocessos. */
export function namedNodes(graph: Graph, prefix = ''): NamedNode[] {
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
  for (const type of EVENT_DEFINITION_TYPES) {
    for (const declaration of declaredOfType(declarations, type)) {
      ids.add(declaration.id);
    }
  }
  for (const id of correlationIds(declarations)) {
    ids.add(id);
  }
  for (const definition of declarations.eventDefinitions) {
    ids.add(definition.id);
  }
  for (const { node } of namedNodes(graph)) {
    for (const definition of node.data.eventDefinitions ?? []) {
      ids.add(definition.id);
    }
  }
  for (const id of collaborationIds(declarations.collaboration)) {
    ids.add(id);
  }
  for (const id of interfaceIds(declarations)) {
    ids.add(id);
  }
  for (const id of contractIds(declarations)) {
    ids.add(id);
  }
  return ids;
}

export interface ItemUsageParams extends UsageParams {
  readonly itemId: string;
}

/** Onde o item é usado: os erros, as escalações e os sinais que o levam e os objetos de dados que o representam. */
export function itemUsage(params: ItemUsageParams): string[] {
  const { graph, declarations, itemId } = params;
  const usage = EVENT_DEFINITION_TYPES.flatMap((type) =>
    declaredOfType(declarations, type)
      .filter((declaration) => structureRefOf(declaration, type) === itemId)
      .map(
        (declaration) => `${EVENT_TYPE_SPECS[type].noun} "${declaration.name}"`,
      ),
  ).concat(structureUsage({ declarations, id: itemId }));
  for (const { node, name } of namedNodes(graph)) {
    if (node.data.itemRef === itemId) {
      usage.push(`objeto de dados "${name}"`);
    }
  }
  return usage;
}

export interface DeclarationUsageParams extends UsageParams {
  readonly type: EventDefinitionType;
  readonly id: string;
}

export function declarationUsage(params: DeclarationUsageParams): string[] {
  const { graph, declarations, type, id } = params;
  const refersTo = (definition: EventDefinition) =>
    definition.type === type && definitionRef(definition) === id;
  const usage = declarations.eventDefinitions
    .filter(refersTo)
    .map(() => 'uma definição reutilizável');
  for (const { node, name } of namedNodes(graph)) {
    const usedByTask = type === 'message' && node.data.messageRef === id;
    if (usedByTask || (node.data.eventDefinitions ?? []).some(refersTo)) {
      usage.push(`bloco "${name}"`);
    }
  }
  if (type === 'message') {
    usage.push(...messageUsage({ declarations, id }));
  }
  usage.push(...operationsUsing({ declarations, type, id }));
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

/** O id que um item de dados tinha e o que ele passa a ter. */
export interface ItemRenaming {
  readonly from: string;
  readonly to: string;
}

export interface RenameItemParams extends ItemRenaming {
  readonly declarations: Declarations;
}

export interface RenameItemRefsParams<N extends GraphNode, E extends GraphEdge>
  extends ItemRenaming {
  readonly graph: Graph<N, E>;
}

/** Leva o id novo do item aos objetos de dados que o representam, inclusive nos subprocessos. */
export function renameItemRefs<N extends GraphNode, E extends GraphEdge>(
  params: RenameItemRefsParams<N, E>,
): Graph<N, E> {
  const { graph, from, to } = params;
  const nodes = graph.nodes.map((node) => {
    const { process, itemRef } = node.data;
    if (process !== undefined) {
      const renamed = renameItemRefs({ graph: process, from, to });
      return { ...node, data: { ...node.data, process: renamed } };
    }
    return itemRef === from
      ? { ...node, data: { ...node.data, itemRef: to } }
      : node;
  });
  return { nodes, edges: graph.edges };
}

function withList(
  declarations: Declarations,
  type: EventDefinitionType,
  change: (list: readonly EventDeclaration[]) => readonly EventDeclaration[],
): Declarations {
  const key = EVENT_TYPE_SPECS[type].listKey;
  return { ...declarations, [key]: change(declarations[key]) };
}

export interface ChooseStructureParams<T extends EventDeclaration> {
  readonly declaration: T;
  readonly type: EventDefinitionType;
  /** Sem estrutura, a declaração não leva dados. */
  readonly itemId: string | undefined;
}

/** A declaração com outra estrutura de dados, no membro que o tipo dela usa. */
export function withStructure<T extends EventDeclaration>({
  declaration,
  type,
  itemId,
}: ChooseStructureParams<T>): T {
  return { ...declaration, [EVENT_TYPE_SPECS[type].structureMember]: itemId };
}

/** Troca o id do item e a referência de quem aponta para ele. */
export function renameItem({
  declarations,
  from,
  to,
}: RenameItemParams): Declarations {
  let renamed = changeItem({
    declarations,
    id: from,
    change: (item) => ({ ...item, id: to }),
  });
  for (const type of EVENT_DEFINITION_TYPES) {
    renamed = withList(renamed, type, (list) =>
      list.map((declaration) =>
        structureRefOf(declaration, type) === from
          ? withStructure({ declaration, type, itemId: to })
          : declaration,
      ),
    );
  }
  return withRenamedStructure({ declarations: renamed, from, to });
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

export interface NewDeclarationParams {
  readonly declarations: Declarations;
  readonly type: EventDefinitionType;
  readonly id: string;
}

/** Uma declaração nova, com o nome e, quando o tipo tem, o código sugeridos que nenhuma outra usa. */
export function addDeclaration({
  declarations,
  type,
  id,
}: NewDeclarationParams): Declarations {
  const { baseName, baseCode, codeMember } = EVENT_TYPE_SPECS[type];
  const existing = declaredOfType(declarations, type);
  const names = new Set(existing.map((declaration) => declaration.name));
  const name = numberedName({ base: baseName, taken: names });
  const code =
    codeMember === undefined
      ? {}
      : { [codeMember]: numberedCode({ existing, codeMember, baseCode }) };
  return withList(declarations, type, (list) => [
    ...list,
    { id, name, ...code },
  ]);
}

interface NumberedCodeParams {
  readonly existing: readonly EventDeclaration[];
  readonly codeMember: CodeMember;
  readonly baseCode: string;
}

function numberedCode({
  existing,
  codeMember,
  baseCode,
}: NumberedCodeParams): string {
  const taken = new Set(
    existing.map(
      (declaration) =>
        (declaration as Partial<Record<CodeMember, string>>)[codeMember] ?? '',
    ),
  );
  return numberedName({ base: baseCode, taken });
}

export interface ChangeDeclarationParams<T extends EventDeclaration> {
  readonly declarations: Declarations;
  readonly type: EventDefinitionType;
  readonly id: string;
  readonly change: (declaration: T) => T;
}

export function changeDeclaration<T extends EventDeclaration>(
  params: ChangeDeclarationParams<T>,
): Declarations {
  const { declarations, type, id, change } = params;
  return withList(declarations, type, (list) =>
    replaceById({
      items: list as readonly T[],
      id,
      change,
    }),
  );
}

export interface RemoveDeclarationParams extends RemoveParams {
  readonly type: EventDefinitionType;
}

export function removeDeclaration({
  declarations,
  type,
  id,
}: RemoveDeclarationParams): Declarations {
  return withList(declarations, type, (list) =>
    list.filter((declaration) => declaration.id !== id),
  );
}

/** Uma definição reutilizável do tipo, que começa valendo para qualquer declaração dele. */
export function addReusableDefinition({
  declarations,
  type,
  id,
}: NewDeclarationParams): Declarations {
  return {
    ...declarations,
    eventDefinitions: [...declarations.eventDefinitions, { id, type }],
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
