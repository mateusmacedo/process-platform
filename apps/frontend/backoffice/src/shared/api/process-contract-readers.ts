import {
  isCount,
  isFilledText,
  isPositiveInteger,
  isRecord,
  isTimestamp,
  knownOption,
} from '@/shared/process/stored-values';

import { listOf } from './access-contract';
import type { Page } from './board-contract';
import {
  type ChangedDeclaration,
  type ChangedItem,
  type DeclarationChanges,
  type DraftRevision,
  type ItemChanges,
  type LevelIssues,
  MESSAGE_FLOW_SIDES,
  type NodeField,
  type NodePort,
  type NodeType,
  type OperationInUse,
  type ProcessDraft,
  type ProcessSummary,
  type ProcessVersionRead,
  type RevisionComparison,
  type RevisionRef,
  type RevisionSummary,
  type ValidationIssue,
  type ValidationResult,
  type VersionSummary,
} from './process-contract';

function text(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

function textOrNull(value: unknown): string | null {
  return typeof value === 'string' ? value : null;
}

function toRevisionRef(value: unknown): RevisionRef | null {
  if (!isRecord(value)) {
    return null;
  }
  const { id, number } = value;
  if (!isFilledText(id) || !isPositiveInteger(number)) {
    return null;
  }
  return { id, number };
}

export function toProcessSummary(value: unknown): ProcessSummary | null {
  if (!isRecord(value)) {
    return null;
  }
  const { id, name, archived, lastVersion, updatedAt, revision } = value;
  const draftRevision = toRevisionRef(value.draftRevision);
  const hasLastVersion = lastVersion === null || isPositiveInteger(lastVersion);
  if (
    !isFilledText(id) ||
    !isFilledText(name) ||
    typeof archived !== 'boolean' ||
    draftRevision === null ||
    !hasLastVersion ||
    !isTimestamp(updatedAt) ||
    !isCount(revision)
  ) {
    return null;
  }
  return {
    id,
    name,
    description: textOrNull(value.description),
    archived,
    draftRevision,
    lastVersion,
    updatedAt,
    revision,
  };
}

function toDraftRevision(value: unknown): DraftRevision | null {
  const ref = toRevisionRef(value);
  if (ref === null || !isRecord(value)) {
    return null;
  }
  const { author, at } = value;
  if (!isFilledText(author) || !isTimestamp(at)) {
    return null;
  }
  return { ...ref, author, at };
}

export function toProcessDraft(value: unknown): ProcessDraft | null {
  if (!isRecord(value) || !isRecord(value.document)) {
    return null;
  }
  const revision = toDraftRevision(value.revision);
  return revision === null ? null : { revision, document: value.document };
}

function toRevisionSummary(value: unknown): RevisionSummary | null {
  const revision = toDraftRevision(value);
  if (revision === null || !isRecord(value) || !isFilledText(value.hash)) {
    return null;
  }
  const { hash, restoredFrom } = value;
  return isPositiveInteger(restoredFrom)
    ? { ...revision, hash, restoredFrom }
    : { ...revision, hash };
}

export function toRevisions(value: unknown): readonly RevisionSummary[] | null {
  return isRecord(value) ? listOf(value.items, toRevisionSummary) : null;
}

export function toRevisionPage(value: unknown): Page<RevisionSummary> | null {
  const items = toRevisions(value);
  if (items === null || !isRecord(value)) {
    return null;
  }
  return { items, nextCursor: textOrNull(value.nextCursor) };
}

function toNodePort(value: unknown): NodePort | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  const { direction } = value;
  if (direction !== 'in' && direction !== 'out') {
    return null;
  }
  return { id: value.id, direction };
}

function toNodeField(value: unknown): NodeField | null {
  if (!isRecord(value)) {
    return null;
  }
  const { name, type, required } = value;
  if (!isFilledText(name) || !isFilledText(type)) {
    return null;
  }
  return { name, type, required: required === true };
}

const NAMED_INPUT_LIMITS: Readonly<Record<string, number | null>> = {
  none: 0,
  one: 1,
  many: null,
};

/** O limite de entrada como número (`null` sem limite); aceita também os nomes `none`, `one` e `many` do núcleo. */
function toInputLimit(value: unknown): number | null | undefined {
  if (value === null || isCount(value)) {
    return value;
  }
  if (typeof value === 'string' && Object.hasOwn(NAMED_INPUT_LIMITS, value)) {
    return NAMED_INPUT_LIMITS[value];
  }
  return undefined;
}

function toNodeType(value: unknown): NodeType | null {
  if (!isRecord(value)) {
    return null;
  }
  const { kind, outputMode } = value;
  const inputLimit = toInputLimit(value.inputLimit);
  const ports = listOf(value.ports ?? [], toNodePort);
  const fields = listOf(value.fields ?? [], toNodeField);
  const eventDefinitionTypes = listOf(value.eventDefinitionTypes ?? [], text);
  if (
    !isFilledText(kind) ||
    !isFilledText(outputMode) ||
    inputLimit === undefined ||
    ports === null ||
    fields === null ||
    eventDefinitionTypes === null
  ) {
    return null;
  }
  return {
    kind,
    inputLimit,
    outputMode,
    outputLimit: toInputLimit(value.outputLimit),
    ports,
    fields,
    eventDefinitionTypes,
    messageFlowSide: knownOption({
      value: value.messageFlowSide,
      options: MESSAGE_FLOW_SIDES,
    }),
  };
}

export function toNodeTypes(value: unknown): readonly NodeType[] | null {
  return isRecord(value) ? listOf(value.items, toNodeType) : null;
}

function toIssue(value: unknown): ValidationIssue | null {
  if (!isRecord(value)) {
    return null;
  }
  const { code, severity, message } = value;
  if (!isFilledText(code) || !isFilledText(message)) {
    return null;
  }
  const nodeId = text(value.nodeId) ?? undefined;
  const edgeId = text(value.edgeId) ?? undefined;
  const laneId = text(value.laneId) ?? undefined;
  const itemId = text(value.itemId) ?? undefined;
  const owner = nodeId ?? edgeId ?? laneId;
  const composedKey = [code, owner, itemId]
    .filter((part) => part !== undefined)
    .join(':');
  return {
    key: text(value.key) ?? composedKey,
    code,
    severity: severity === 'warning' ? 'warning' : 'error',
    nodeId,
    edgeId,
    laneId,
    itemId,
    field: text(value.field) ?? undefined,
    message,
  };
}

/** Lê a lista de `issues` de uma resposta de validação ou de um `422 invalid_graph`. */
export function toIssues(value: unknown): readonly ValidationIssue[] | null {
  return isRecord(value) ? listOf(value.issues ?? [], toIssue) : null;
}

function toLevelIssues(value: unknown): LevelIssues | null {
  if (!isRecord(value)) {
    return null;
  }
  const path = listOf(value.path, text);
  const issues = listOf(value.issues ?? [], toIssue);
  return path === null || issues === null ? null : { path, issues };
}

/** Lê a resposta da validação: os problemas do desenho principal e os de cada subprocesso. */
export function toValidation(value: unknown): ValidationResult | null {
  if (!isRecord(value)) {
    return null;
  }
  const issues = listOf(value.issues ?? [], toIssue);
  const levels = listOf(value.levels ?? [], toLevelIssues);
  return issues === null || levels === null ? null : { issues, levels };
}

function idOfItem(value: unknown): string | null {
  if (isFilledText(value)) {
    return value;
  }
  if (!isRecord(value)) {
    return null;
  }
  return text(value.id) ?? text(value.nodeId) ?? text(value.edgeId);
}

function toChangedItem(value: unknown): ChangedItem | null {
  const id = idOfItem(value);
  if (id === null || !isRecord(value)) {
    return null;
  }
  const fields = listOf(value.fields ?? [], text);
  return fields === null ? null : { id, fields };
}

function toItemChanges(value: unknown): ItemChanges | null {
  if (!isRecord(value)) {
    return null;
  }
  const added = listOf(value.added ?? [], idOfItem);
  const removed = listOf(value.removed ?? [], idOfItem);
  const changed = listOf(value.changed ?? [], toChangedItem);
  if (added === null || removed === null || changed === null) {
    return null;
  }
  return { added, removed, changed };
}

function toChangedDeclaration(value: unknown): ChangedDeclaration | null {
  if (!isRecord(value)) {
    return null;
  }
  const declarationId = text(value.declarationId);
  if (declarationId === null) {
    return null;
  }
  const name = text(value.name) ?? declarationId;
  return { declarationId, name, kindLabel: text(value.kindLabel) ?? '' };
}

function toDeclarationChanges(value: unknown): DeclarationChanges | null {
  if (!isRecord(value)) {
    return null;
  }
  const added = listOf(value.added ?? [], toChangedDeclaration);
  const removed = listOf(value.removed ?? [], toChangedDeclaration);
  const changed = listOf(value.changed ?? [], toChangedDeclaration);
  if (added === null || removed === null || changed === null) {
    return null;
  }
  return { added, removed, changed };
}

export function toComparison(value: unknown): RevisionComparison | null {
  if (!isRecord(value)) {
    return null;
  }
  const from = text(value.from);
  const to = text(value.to);
  const nodes = toItemChanges(value.nodes);
  const edges = toItemChanges(value.edges);
  if (from === null || to === null || nodes === null || edges === null) {
    return null;
  }
  const comparison = { from, to, nodes, edges };
  if (value.declarations === undefined || value.declarations === null) {
    return comparison;
  }
  const declarations = toDeclarationChanges(value.declarations);
  return declarations === null ? null : { ...comparison, declarations };
}

export function toVersionSummary(value: unknown): VersionSummary | null {
  if (!isRecord(value)) {
    return null;
  }
  const { number, hash, author, at, active } = value;
  const sourceRevision = isRecord(value.sourceRevision)
    ? value.sourceRevision.id
    : value.sourceRevision;
  if (
    !isPositiveInteger(number) ||
    !isFilledText(hash) ||
    !isFilledText(sourceRevision) ||
    !isFilledText(author) ||
    !isTimestamp(at)
  ) {
    return null;
  }
  return { number, hash, sourceRevision, author, at, active: active !== false };
}

export function toVersions(value: unknown): readonly VersionSummary[] | null {
  return isRecord(value) ? listOf(value.items, toVersionSummary) : null;
}

function toOperationInUse(value: unknown): OperationInUse | null {
  if (!isRecord(value)) {
    return null;
  }
  const { nodeId, interfaceRef, operationRef } = value;
  const path = listOf(value.path, (id) => (isFilledText(id) ? id : null));
  if (
    path === null ||
    !isFilledText(nodeId) ||
    !isFilledText(interfaceRef) ||
    !isFilledText(operationRef)
  ) {
    return null;
  }
  return {
    path,
    nodeId,
    definitionId: textOrNull(value.definitionId),
    interfaceRef,
    operationRef,
    chosen: value.chosen === true,
  };
}

/** NOTE: as operações só informam; sem elas, ou fora do formato, a versão continua legível. */
export function toVersionRead(value: unknown): ProcessVersionRead | null {
  if (!isRecord(value) || !isRecord(value.document)) {
    return null;
  }
  const version = toVersionSummary(value);
  return version === null
    ? null
    : {
        version,
        document: value.document,
        operations: listOf(value.operations, toOperationInUse) ?? [],
      };
}

export function toProcessPage(value: unknown): Page<ProcessSummary> | null {
  if (!isRecord(value)) {
    return null;
  }
  const items = listOf(value.items, toProcessSummary);
  if (items === null) {
    return null;
  }
  return { items, nextCursor: textOrNull(value.nextCursor) };
}
