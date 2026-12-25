/**
 * Edição das definições do processo: itens de dados, erros, escalações, sinais e definições reutilizáveis, sempre
 * devolvendo uma cópia, e onde cada uma é usada, para a remoção ser recusada com o motivo.
 */
import { blockName } from './block-specs';
import type { Graph, GraphNode } from './blocks';
import { collaborationIds } from './collaboration';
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
} from './event-types';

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
  for (const type of EVENT_DEFINITION_TYPES) {
    for (const declaration of declaredOfType(declarations, type)) {
      ids.add(declaration.id);
    }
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
  return ids;
}

export interface ItemUsageParams {
  readonly declarations: Declarations;
  readonly itemId: string;
}

export function itemUsage({ declarations, itemId }: ItemUsageParams): string[] {
  return EVENT_DEFINITION_TYPES.flatMap((type) =>
    declaredOfType(declarations, type)
      .filter((declaration) => declaration.structureRef === itemId)
      .map(
        (declaration) => `${EVENT_TYPE_SPECS[type].noun} "${declaration.name}"`,
      ),
  );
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
    if ((node.data.eventDefinitions ?? []).some(refersTo)) {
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

function withList(
  declarations: Declarations,
  type: EventDefinitionType,
  change: (list: readonly EventDeclaration[]) => readonly EventDeclaration[],
): Declarations {
  const key = EVENT_TYPE_SPECS[type].listKey;
  return { ...declarations, [key]: change(declarations[key]) };
}

/** Troca o id do item e o `structureRef` de quem aponta para ele. */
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
        declaration.structureRef === from
          ? { ...declaration, structureRef: to }
          : declaration,
      ),
    );
  }
  return renamed;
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
