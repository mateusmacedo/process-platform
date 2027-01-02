import {
  SUGGESTION_STEP_KINDS,
  type SuggestionOperation,
} from '@/shared/api/assistance-contract';
import { specOf } from '../../model/block-specs';
import {
  type BlockData,
  type BlockKind,
  type GraphNode,
  INPUT_HANDLE,
} from '../../model/blocks';
import { outputPorts } from '../../model/ports';
import { itemKey } from './item-ref';
import {
  type Assembly,
  type AssemblyStage,
  findNode,
  identityFor,
  replaceNode,
  resolvedId,
} from './materialize-state';
import { nextFreePosition } from './preview-layout';

// WHY: um tipo de bloco que o painel não desenha quebraria a prévia; o passo fica de fora.
const DRAWABLE: ReadonlySet<string> = new Set(SUGGESTION_STEP_KINDS);

interface BlankBlock {
  readonly kind: BlockKind;
  readonly label: string;
}

// WHY: os ramos vêm da proposta, e não os "Sim" e "Não" do editor; o Fim sem desfecho deixa a validação avisar.
function blankData({ kind, label }: BlankBlock): BlockData {
  if (kind === 'start') {
    return { label, trigger: 'manual' };
  }
  if (kind === 'decision') {
    return { label, branches: [] };
  }
  return { label };
}

interface Creation {
  readonly assembly: Assembly;
  readonly operation: SuggestionOperation;
  readonly sourceExcerpt: string;
}

function addBlock({ assembly, operation, sourceExcerpt }: Creation): GraphNode {
  const ref = { nodeId: operation.id };
  const id = identityFor({ assembly, key: itemKey(ref) });
  const kind = operation.kind as BlockKind;
  const label = operation.label || specOf(kind).label;
  const position =
    assembly.positions.get(id) ?? nextFreePosition(assembly.nodes);
  const node = { id, type: kind, position, data: blankData({ kind, label }) };
  assembly.positions.set(id, position);
  assembly.createdIds.add(id);
  assembly.nodes.push(node);
  assembly.origins.push({ ref, id, kind, label, sourceExcerpt });
  return node;
}

interface Link {
  readonly assembly: Assembly;
  readonly source: string;
  readonly handle: string;
  readonly target: string;
}

function addLink({ assembly, source, handle, target }: Link): void {
  const linked = assembly.edges.some(
    (edge) =>
      edge.source === source &&
      edge.sourceHandle === handle &&
      edge.target === target,
  );
  if (linked) {
    return;
  }
  const key = `edge:${JSON.stringify([source, handle, target])}`;
  assembly.edges.push({
    id: identityFor({ assembly, key }),
    source,
    target,
    sourceHandle: handle,
    targetHandle: INPUT_HANDLE,
  });
}

function firstHandle(node: GraphNode): string {
  return outputPorts(node)[0]?.id ?? '';
}

export function addBlocks({ assembly, steps }: AssemblyStage): void {
  for (const { operation, sourceExcerpt } of steps) {
    const { type, kind } = operation;
    const creates = type === 'addStep' || type === 'insertStep';
    if (creates && DRAWABLE.has(kind)) {
      addBlock({ assembly, operation, sourceExcerpt });
    }
  }
}

export function addBranches({ assembly, steps }: AssemblyStage): void {
  for (const { operation, sourceExcerpt } of steps) {
    if (operation.type !== 'addBranch') {
      continue;
    }
    const node = findNode({ assembly, nodeId: operation.nodeId });
    if (node === undefined) {
      continue;
    }
    const ref = { nodeId: operation.nodeId, branchId: operation.id };
    const id = identityFor({ assembly, key: itemKey(ref) });
    const { label } = operation;
    const branches = [...(node.data.branches ?? []), { id, label }];
    replaceNode({
      assembly,
      node: { ...node, data: { ...node.data, branches } },
    });
    assembly.origins.push({
      ref,
      id,
      kind: 'branch',
      label,
      sourceExcerpt,
    });
  }
}

interface EdgeLookup {
  readonly assembly: Assembly;
  readonly edgeId: string;
}

// WHY: a ligação que a própria proposta criou é citada como `origem/porta`, com os identificadores temporários.
export function findEdge({ assembly, edgeId }: EdgeLookup) {
  const existing = assembly.edges.find((edge) => edge.id === edgeId);
  if (existing !== undefined) {
    return existing;
  }
  const [nodeId = '', port = ''] = edgeId.split('/');
  const source = resolvedId({ assembly, ref: { nodeId } });
  const handle = resolvedId({ assembly, ref: { nodeId, branchId: port } });
  return assembly.edges.find(
    (edge) => edge.source === source && edge.sourceHandle === handle,
  );
}

interface Insertion {
  readonly assembly: Assembly;
  readonly operation: SuggestionOperation;
}

function insertIntoEdge({ assembly, operation }: Insertion): void {
  const { id, edgeId, port } = operation;
  const edge = findEdge({ assembly, edgeId });
  const node = findNode({ assembly, nodeId: id });
  if (edge === undefined || node === undefined) {
    return;
  }
  assembly.edges = assembly.edges.map((current) =>
    current === edge ? { ...edge, target: node.id } : current,
  );
  const handle = outgoingHandle({ assembly, node, nodeId: id, port });
  addLink({ assembly, source: node.id, handle, target: edge.target });
}

interface Outgoing {
  readonly assembly: Assembly;
  readonly node: GraphNode;
  /** O bloco como a operação o cita. */
  readonly nodeId: string;
  /** Vazio é a primeira saída do bloco. */
  readonly port: string;
}

function outgoingHandle({ assembly, node, nodeId, port }: Outgoing): string {
  return port === ''
    ? firstHandle(node)
    : resolvedId({ assembly, ref: { nodeId, branchId: port } });
}

function hasInput({ assembly, nodeId }: NodeInput): boolean {
  const node = findNode({ assembly, nodeId });
  return assembly.edges.some((edge) => edge.target === node?.id);
}

interface NodeInput {
  readonly assembly: Assembly;
  readonly nodeId: string;
}

/**
 * Põe cada bloco novo no meio da ligação citada.
 *
 * WHY: roda duas vezes, antes do que remove e junto do que liga, porque a ligação citada pode ser uma que já existia ou
 * uma que a própria proposta cria; o bloco que já entrou fica como está.
 */
export function insertBlocks({ assembly, steps }: AssemblyStage): void {
  for (const { operation } of steps) {
    const pending =
      operation.type === 'insertStep' &&
      !hasInput({ assembly, nodeId: operation.id });
    if (pending) {
      insertIntoEdge({ assembly, operation });
    }
  }
}

export function connectBlocks({ assembly, steps }: AssemblyStage): void {
  for (const step of steps) {
    const { operation } = step;
    if (operation.type === 'insertStep') {
      insertBlocks({ assembly, steps: [step] });
      continue;
    }
    if (operation.type !== 'connect') {
      continue;
    }
    const { nodeId, port, targetId } = operation;
    const source = findNode({ assembly, nodeId });
    const target = findNode({ assembly, nodeId: targetId });
    if (source === undefined || target === undefined) {
      continue;
    }
    const handle = outgoingHandle({ assembly, node: source, nodeId, port });
    addLink({ assembly, source: source.id, handle, target: target.id });
  }
}
