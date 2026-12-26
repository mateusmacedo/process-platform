import {
  exitKey,
  type StepProgress,
  type StepState,
  stepRefOf,
} from '@/shared/process/step-marks';
import { isOutOfFlow, kindOf } from '../model/block-specs';
import type { Graph, GraphEdge, GraphNode } from '../model/blocks';
import { sourceHandleOf } from '../model/connections';
import { flowEdges } from '../model/data-links';
import type { ProcessPath } from '../model/subprocess';

/** Marca de um bloco no diagrama da execução: o estado da etapa ou, no Evento de borda, que ele foi acionado. */
export type RunMark = StepState | 'raised';

/** Nome de cada marca na tela e para o leitor de tela. */
export const MARK_TEXT: Readonly<Record<RunMark, string>> = {
  active: 'Etapa atual',
  waiting: 'Em espera',
  done: 'Concluída',
  raised: 'Borda acionada',
};

/** Como a conexão por onde a execução já passou é chamada na tela e para o leitor de tela. */
export const TAKEN_TEXT = 'Caminho percorrido';

/** Endereço do subprocesso aberto no diagrama; `undefined` no processo principal. */
export function levelScope(path: ProcessPath): string | undefined {
  let scope: string | undefined;
  for (const id of path) {
    scope = stepRefOf({ scope, id });
  }
  return scope;
}

/** O que a execução diz sobre o nível mostrado no diagrama. */
export interface LevelRun {
  /** Blocos e conexões do nível mostrado. */
  readonly graph: Graph;
  /** Endereço do subprocesso que contém o nível; sem ele, o nível é o processo principal. */
  readonly scope?: string;
  readonly states: ReadonlyMap<string, StepState>;
  readonly takenExits: ReadonlySet<string>;
}

interface ExceptionKeyParams {
  readonly node: GraphNode;
  readonly scope?: string;
}

/**
 * Chave do desvio por um Evento de borda: o endereço da etapa a que ele está preso e o id do próprio bloco.
 * `undefined` quando o bloco está solto, porque sem etapa não há desvio.
 */
function exceptionKey(params: ExceptionKeyParams): string | undefined {
  const { node, scope } = params;
  if (node.parentId === undefined) {
    return undefined;
  }
  const stepRef = stepRefOf({ scope, id: node.parentId });
  return exitKey({ stepRef, exitId: node.id });
}

interface NodeMarkParams extends Omit<LevelRun, 'graph'> {
  readonly node: GraphNode;
}

function nodeMark(params: NodeMarkParams): RunMark | undefined {
  const { node, scope, states, takenExits } = params;
  const kind = kindOf(node);
  if (isOutOfFlow(kind)) {
    return undefined;
  }
  if (kind === 'exception') {
    const key = exceptionKey({ node, scope });
    return key !== undefined && takenExits.has(key) ? 'raised' : undefined;
  }
  return states.get(stepRefOf({ scope, id: node.id }));
}

/** Marca de cada bloco do nível, pelo id; bloco que a execução ainda não alcançou fica sem marca. */
export function nodeMarks(params: LevelRun): ReadonlyMap<string, RunMark> {
  const { graph, scope, states, takenExits } = params;
  const marks = new Map<string, RunMark>();
  for (const node of graph.nodes) {
    const mark = nodeMark({ node, scope, states, takenExits });
    if (mark !== undefined) {
      marks.set(node.id, mark);
    }
  }
  return marks;
}

export interface LevelProgressParams {
  readonly graph: Graph;
  /** Endereço do subprocesso que contém o nível; sem ele, o nível é o processo principal. */
  readonly scope?: string;
  readonly progress: ReadonlyMap<string, StepProgress>;
}

/** Andamento de cada Laço e de cada "para cada" do nível com andamento em curso, pelo id do bloco. */
export function levelProgress(
  params: LevelProgressParams,
): ReadonlyMap<string, StepProgress> {
  const { graph, scope, progress } = params;
  const byNode = new Map<string, StepProgress>();
  for (const node of graph.nodes) {
    const found = progress.get(stepRefOf({ scope, id: node.id }));
    if (found !== undefined) {
      byNode.set(node.id, found);
    }
  }
  return byNode;
}

/** O que o andamento conta: as passagens de um Laço, os itens de um "para cada" ou as instâncias da etapa que se repete. */
export type ProgressUnit = 'passes' | 'items' | 'instances';

interface UnitWords {
  readonly one: string;
  readonly many: string;
}

const UNIT_WORDS: Readonly<Record<ProgressUnit, UnitWords>> = {
  passes: { one: 'passagem', many: 'passagens' },
  items: { one: 'item', many: 'itens' },
  instances: { one: 'instância', many: 'instâncias' },
};

export interface ProgressTextParams {
  readonly progress: StepProgress;
  readonly unit: ProgressUnit;
}

/** O andamento em palavras: "2 de 3 passagens" no Laço, "2 de 5 itens" no "para cada" e "2 de 3 instâncias" na repetição. */
export function progressText({ progress, unit }: ProgressTextParams): string {
  const { done, total } = progress;
  const words = UNIT_WORDS[unit];
  const counted = total === 1 ? words.one : words.many;
  return `${done} de ${total} ${counted}`;
}

interface EdgeKeyParams {
  readonly graph: Graph;
  readonly edge: GraphEdge;
  readonly scope?: string;
}

/**
 * Chave da saída que a conexão representa, na convenção do motor. A conexão que sai de um Evento de borda vale pelo
 * desvio da etapa a que ele está preso.
 */
function edgeKey(params: EdgeKeyParams): string | undefined {
  const { graph, edge, scope } = params;
  const source = graph.nodes.find((node) => node.id === edge.source);
  if (source === undefined) {
    return undefined;
  }
  if (kindOf(source) === 'exception') {
    return exceptionKey({ node: source, scope });
  }
  const stepRef = stepRefOf({ scope, id: source.id });
  return exitKey({ stepRef, exitId: sourceHandleOf(edge) });
}

/** Ids das conexões do nível por onde a execução já passou; a de dados nunca entra, porque o fluxo não passa por ela. */
export function takenEdgeIds(params: LevelRun): ReadonlySet<string> {
  const { graph, scope, takenExits } = params;
  const taken = new Set<string>();
  for (const edge of flowEdges(graph)) {
    const key = edgeKey({ graph, edge, scope });
    if (key !== undefined && takenExits.has(key)) {
      taken.add(edge.id);
    }
  }
  return taken;
}
