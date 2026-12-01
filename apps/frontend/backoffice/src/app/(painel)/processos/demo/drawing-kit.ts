import { autoLayout } from '../model/auto-layout';
import {
  type BlockData,
  type BlockKind,
  type Graph,
  type GraphEdge,
  type GraphNode,
  hasRole,
  INPUT_HANDLE,
  type InnerProcess,
  kindOf,
  OUTPUT_HANDLE,
} from '../model/blocks';
import { attachException } from '../model/composite';
import {
  DOCUMENT_VERSION,
  LANE_WIDTH,
  type Lane,
  type ProcessDocument,
} from '../model/document';
import { parseDocument, serializeDocument } from '../model/draft';
import { BLOCK_SIZE, GRID_STEP } from '../model/geometry';

export interface BlockParams {
  readonly id: string;
  readonly type: BlockKind;
  /** Raia do bloco, quando o processo tem raias. */
  readonly lane?: string;
  readonly data: BlockData;
}

/**
 * Os dados do bloco com a chave de cada campo escrita: o id do campo é o nome dele nas expressões.
 *
 * WHY: sem a chave escrita, vale a sugerida pelo rótulo, e trocar o rótulo de um campo quebraria as expressões que o
 * leem.
 */
function withFieldKeys(data: BlockData): BlockData {
  if (data.fields === undefined) {
    return data;
  }
  const fields = data.fields.map((field) => ({
    ...field,
    key: field.key ?? field.id,
  }));
  return { ...data, fields };
}

/** Bloco ainda sem lugar no canvas; quem o posiciona é o `drawingOf`. */
export function block({ id, type, lane, data }: BlockParams): GraphNode {
  const keyed = withFieldKeys(data);
  const placed = lane === undefined ? keyed : { ...keyed, laneId: lane };
  return { id, type, position: { x: 0, y: 0 }, data: placed };
}

export interface LinkParams {
  readonly source: string;
  readonly target: string;
  /** Saída de onde a conexão parte; sem ela, a saída única do bloco. */
  readonly handle?: string;
}

export function link({
  source,
  target,
  handle = OUTPUT_HANDLE,
}: LinkParams): GraphEdge {
  return {
    id: `${source}-${handle}-${target}`,
    source,
    target,
    sourceHandle: handle,
    targetHandle: INPUT_HANDLE,
  };
}

/** Evento de exceção e a tarefa a que ele fica preso. */
export interface ExceptionParams {
  readonly taskId: string;
  readonly id: string;
  readonly data: BlockData;
}

export type NoteSide = 'left' | 'right';

/** Anotação posta ao lado de um bloco, na mesma altura dele. */
export interface NoteParams {
  readonly id: string;
  readonly text: string;
  readonly beside: string;
  readonly side?: NoteSide;
}

export interface LaneName {
  readonly id: string;
  readonly name: string;
}

export interface DrawingParams {
  readonly lanes?: readonly LaneName[];
  readonly blocks: readonly GraphNode[];
  readonly links: readonly GraphEdge[];
  readonly exceptions?: readonly ExceptionParams[];
  readonly notes?: readonly NoteParams[];
}

const NOTE_GAP = 3 * GRID_STEP;

interface InLaneParams {
  readonly node: GraphNode;
  readonly lanes: readonly Lane[];
}

/** O bloco como o editor o deixa dentro da raia: a Tarefa humana e a Aprovação com o papel da raia. */
function inLane({ node, lanes }: InLaneParams): GraphNode {
  const { laneId } = node.data;
  if (laneId === undefined) {
    return node;
  }
  const lane = lanes.find((candidate) => candidate.id === laneId);
  if (lane === undefined) {
    throw new Error(`O bloco ${node.id} aponta uma raia que não existe.`);
  }
  if (!hasRole(kindOf(node))) {
    return node;
  }
  return { ...node, data: { ...node.data, role: lane.name } };
}

interface WithExceptionsParams {
  readonly graph: Graph;
  readonly exceptions: readonly ExceptionParams[];
}

function withExceptions(params: WithExceptionsParams): Graph {
  let current = params.graph;
  for (const { taskId, id, data } of params.exceptions) {
    current = attachException({
      graph: current,
      taskId,
      block: block({ id, type: 'exception', data }),
    });
  }
  return current;
}

interface NoteBlockParams {
  /** Desenho já organizado, de onde sai a posição do bloco ao lado. */
  readonly graph: Graph;
  readonly note: NoteParams;
}

function noteBlock({ graph, note }: NoteBlockParams): GraphNode {
  const anchor = graph.nodes.find((node) => node.id === note.beside);
  if (anchor === undefined) {
    throw new Error(`A anotação ${note.id} aponta um bloco que não existe.`);
  }
  const shift = BLOCK_SIZE.width + NOTE_GAP;
  const x = anchor.position.x + (note.side === 'left' ? -shift : shift);
  return {
    id: note.id,
    type: 'annotation',
    position: { x, y: anchor.position.y },
    data: { label: note.text },
  };
}

/** Canvas interno de um subprocesso, já organizado. */
export function innerProcessOf(params: DrawingParams): InnerProcess {
  return drawingOf(params).graph;
}

/**
 * Monta o documento do editor a partir dos blocos e das conexões: prende as exceções, organiza o desenho como o botão
 * "Organizar" e põe as anotações ao lado dos blocos delas.
 *
 * WHY: o documento volta pela leitura do editor, e a leitura que precisa ajustar algum valor interrompe com erro; o
 * desenho de demonstração é o que o editor grava, e não um formato parecido.
 */
export function drawingOf(params: DrawingParams): ProcessDocument {
  const { blocks, links, exceptions = [], notes = [] } = params;
  const lanes: Lane[] = (params.lanes ?? []).map((lane) => ({
    ...lane,
    width: LANE_WIDTH,
  }));
  const nodes = blocks.map((node) => inLane({ node, lanes }));
  const attached = withExceptions({
    graph: { nodes, edges: links },
    exceptions,
  });
  const arranged = autoLayout({ graph: attached, lanes });
  const noteBlocks = notes.map((note) =>
    noteBlock({ graph: arranged.graph, note }),
  );
  const text = serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: arranged.lanes,
    graph: {
      nodes: [...arranged.graph.nodes, ...noteBlocks],
      edges: arranged.graph.edges,
    },
  });
  const reading = parseDocument(text);
  if (reading === null || reading.adjusted > 0) {
    throw new Error('O editor não leu o desenho de demonstração sem ajuste.');
  }
  return reading.document;
}
