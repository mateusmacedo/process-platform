import { blockName, type GraphNode, kindOf, specOf } from './blocks';
import type { ProcessDocument } from './document';
import type { LabeledEdge } from './editing';

/** O que aconteceu com um elemento entre as duas revisões. */
export type RevisionChange = 'added' | 'removed' | 'changed';

export interface BlockChange {
  readonly nodeId: string;
  /** Nome do bloco na revisão mais nova, ou na antiga quando ele saiu. */
  readonly name: string;
  readonly kindLabel: string;
  readonly change: RevisionChange;
  /** O que mudou no bloco alterado, em PT-BR, sem repetição. */
  readonly fields: readonly string[];
}

export interface ConnectionChange {
  readonly edgeId: string;
  /** "Conexão de X para Y", com o rótulo quando houver. */
  readonly description: string;
  readonly change: RevisionChange;
}

export interface LaneChange {
  readonly laneId: string;
  readonly name: string;
  readonly change: RevisionChange;
  /** Nome anterior da raia renomeada. */
  readonly previousName?: string;
}

/** Diferença entre dois desenhos do mesmo processo, sem a arrumação visual (posição dos blocos e largura das raias). */
export interface RevisionDiff {
  readonly blocks: readonly BlockChange[];
  readonly connections: readonly ConnectionChange[];
  readonly lanes: readonly LaneChange[];
}

/** Nome em PT-BR de cada dado do bloco; o que não está aqui aparece como "outros dados". */
const FIELD_TEXT: Readonly<Record<string, string>> = {
  label: 'título',
  description: 'descrição',
  laneId: 'raia',
  branches: 'caminhos',
  defaultBranchId: 'caminho padrão',
  automatic: 'decisão automática',
  trigger: 'gatilho de início',
  schedule: 'agendamento',
  triggerMessage: 'mensagem de início',
  role: 'papel',
  instructions: 'instruções',
  expectedResult: 'resultado esperado',
  milestone: 'marco do quadro',
  dueIn: 'prazo',
  system: 'sistema',
  operation: 'operação',
  inputs: 'entradas',
  outputs: 'saídas',
  recipient: 'destinatário',
  channel: 'canal',
  content: 'conteúdo',
  eventName: 'evento esperado',
  deadline: 'prazo da espera',
  timerMode: 'tipo de espera',
  duration: 'duração',
  until: 'data da espera',
  pairId: 'par da junção',
  exceptionTrigger: 'gatilho da exceção',
  timeout: 'tempo limite',
  interrupting: 'interrupção da atividade',
  goal: 'objetivo',
  process: 'desenho do subprocesso',
  outcome: 'desfecho',
  outcomeLabel: 'nome do desfecho',
  fields: 'campos',
  key: 'chave nas expressões',
  dataInputs: 'dados de entrada',
  dataOutputs: 'dados de saída',
};

const OTHER_DATA = 'outros dados';

/** Texto estável de um valor, com as chaves dos objetos em ordem, para comparar sem depender da ordem gravada. */
function stableText(value: unknown): string {
  if (Array.isArray(value)) {
    return `[${value.map(stableText).join(',')}]`;
  }
  if (value !== null && typeof value === 'object') {
    const entries = Object.entries(value as Record<string, unknown>)
      .filter(([, item]) => item !== undefined)
      .sort(([a], [b]) => a.localeCompare(b));
    const members = entries.map(stableMember).join(',');
    return `{${members}}`;
  }
  return JSON.stringify(value) ?? 'undefined';
}

function stableMember([key, item]: readonly [string, unknown]): string {
  return `${key}:${stableText(item)}`;
}

interface PairParams<T> {
  readonly before: T;
  readonly after: T;
}

/** Os dados do bloco que mudaram, pelo nome em PT-BR, mais o tipo e a etapa dona. */
function changedFields({ before, after }: PairParams<GraphNode>): string[] {
  const fields = new Set<string>();
  if (kindOf(before) !== kindOf(after)) {
    fields.add('tipo');
  }
  if (before.parentId !== after.parentId) {
    fields.add('etapa a que está presa');
  }
  const beforeData = before.data as Record<string, unknown>;
  const afterData = after.data as Record<string, unknown>;
  const keys = new Set([...Object.keys(beforeData), ...Object.keys(afterData)]);
  for (const key of keys) {
    if (stableText(beforeData[key]) !== stableText(afterData[key])) {
      fields.add(FIELD_TEXT[key] ?? OTHER_DATA);
    }
  }
  return [...fields];
}

function blockOf(
  node: GraphNode,
  change: RevisionChange,
  fields: string[],
): BlockChange {
  return {
    nodeId: node.id,
    name: blockName(node),
    kindLabel: specOf(kindOf(node)).label,
    change,
    fields,
  };
}

function blockChanges({
  before,
  after,
}: PairParams<ProcessDocument>): BlockChange[] {
  const old = new Map(before.graph.nodes.map((node) => [node.id, node]));
  const current = new Set(after.graph.nodes.map((node) => node.id));
  const changes: BlockChange[] = [];
  for (const node of after.graph.nodes) {
    const previous = old.get(node.id);
    if (previous === undefined) {
      changes.push(blockOf(node, 'added', []));
      continue;
    }
    const fields = changedFields({ before: previous, after: node });
    if (fields.length > 0) {
      changes.push(blockOf(node, 'changed', fields));
    }
  }
  for (const node of before.graph.nodes) {
    if (!current.has(node.id)) {
      changes.push(blockOf(node, 'removed', []));
    }
  }
  return changes;
}

interface DescribeParams {
  readonly edge: LabeledEdge;
  readonly nodes: readonly GraphNode[];
}

function describeEdge({ edge, nodes }: DescribeParams): string {
  const nameOf = (id: string) => {
    const node = nodes.find((candidate) => candidate.id === id);
    return node ? blockName(node) : id;
  };
  const base = `Conexão de ${nameOf(edge.source)} para ${nameOf(edge.target)}`;
  const label = edge.data?.label?.trim();
  return label ? `${base}, ${label}` : base;
}

/** A conexão sem o que é só da tela, como a seleção. */
function edgeShape(edge: LabeledEdge): string {
  return stableText({
    source: edge.source,
    target: edge.target,
    sourceHandle: edge.sourceHandle ?? null,
    targetHandle: edge.targetHandle ?? null,
    data: edge.data ?? null,
  });
}

function connectionChanges({
  before,
  after,
}: PairParams<ProcessDocument>): ConnectionChange[] {
  const old = new Map(before.graph.edges.map((edge) => [edge.id, edge]));
  const current = new Set(after.graph.edges.map((edge) => edge.id));
  const changes: ConnectionChange[] = [];
  for (const edge of after.graph.edges) {
    const previous = old.get(edge.id);
    const description = describeEdge({ edge, nodes: after.graph.nodes });
    if (previous === undefined) {
      changes.push({ edgeId: edge.id, description, change: 'added' });
    } else if (edgeShape(previous) !== edgeShape(edge)) {
      changes.push({ edgeId: edge.id, description, change: 'changed' });
    }
  }
  for (const edge of before.graph.edges) {
    if (!current.has(edge.id)) {
      const description = describeEdge({ edge, nodes: before.graph.nodes });
      changes.push({ edgeId: edge.id, description, change: 'removed' });
    }
  }
  return changes;
}

function laneChanges({
  before,
  after,
}: PairParams<ProcessDocument>): LaneChange[] {
  const old = new Map(before.lanes.map((lane) => [lane.id, lane]));
  const current = new Set(after.lanes.map((lane) => lane.id));
  const changes: LaneChange[] = [];
  for (const lane of after.lanes) {
    const previous = old.get(lane.id);
    if (previous === undefined) {
      changes.push({ laneId: lane.id, name: lane.name, change: 'added' });
    } else if (previous.name !== lane.name) {
      changes.push({
        laneId: lane.id,
        name: lane.name,
        change: 'changed',
        previousName: previous.name,
      });
    }
  }
  for (const lane of before.lanes) {
    if (!current.has(lane.id)) {
      changes.push({ laneId: lane.id, name: lane.name, change: 'removed' });
    }
  }
  return changes;
}

export interface RevisionDiffParams {
  /** A revisão mais antiga. */
  readonly before: ProcessDocument;
  /** A revisão mais nova. */
  readonly after: ProcessDocument;
}

/**
 * O que mudou entre duas revisões do desenho, pelo id estável de cada bloco, conexão e raia. WHY: posição e largura
 * ficam de fora porque arrumar o desenho não muda o processo; a troca de raia conta, porque muda o responsável.
 */
export function revisionDiff(params: RevisionDiffParams): RevisionDiff {
  return {
    blocks: blockChanges(params),
    connections: connectionChanges(params),
    lanes: laneChanges(params),
  };
}

/** As duas revisões têm o mesmo processo. */
export function isSameRevision(diff: RevisionDiff): boolean {
  return (
    diff.blocks.length === 0 &&
    diff.connections.length === 0 &&
    diff.lanes.length === 0
  );
}
