import {
  type DisplayEdgesParams,
  displayEdges,
  displayNodes,
  type ProcessEdge,
  type ProcessGraph,
  type ProcessNode,
} from '../process-graph';
import { MARK_TEXT, type RunMark, TAKEN_TEXT } from './run-marks';

/** Tipo das conexões do diagrama da execução no React Flow. */
export const RUN_EDGE_TYPE = 'run';

/** O diagrama da execução não valida o desenho: nenhum bloco ou conexão aparece com problema. */
export const NO_ISSUES: DisplayEdgesParams['issuesById'] = new Map();

export interface RunNodesParams {
  readonly nodes: readonly ProcessNode[];
  readonly marks: ReadonlyMap<string, RunMark>;
}

/**
 * Blocos como aparecem no diagrama da execução: os do editor, com a moldura da marca e o estado dito no nome para o
 * leitor de tela. Bloco sem marca fica como no editor.
 */
export function runNodes(params: RunNodesParams): ProcessNode[] {
  const { nodes, marks } = params;
  return displayNodes(nodes).map((node) => {
    const mark = marks.get(node.id);
    if (mark === undefined) {
      return node;
    }
    const classes = ['process-run-node', `process-run-node--${mark}`];
    if (node.className) {
      classes.push(node.className);
    }
    return {
      ...node,
      className: classes.join(' '),
      ariaLabel: `${node.ariaLabel}, ${MARK_TEXT[mark].toLowerCase()}`,
    };
  });
}

export interface RunEdgesParams {
  readonly graph: ProcessGraph;
  readonly takenEdges: ReadonlySet<string>;
  /** Bloco selecionado: as conexões dele ganham destaque e as outras recuam. */
  readonly focusId?: string | null;
}

/** Como a conexão aparece em relação ao bloco selecionado. */
type EdgeFocus = 'out' | 'in' | 'dim';

/** O que o nome da conexão ganha para o leitor de tela quando ela toca o bloco selecionado. */
const FOCUS_TEXT: Readonly<Record<EdgeFocus, string>> = {
  out: 'sai do bloco selecionado',
  in: 'chega ao bloco selecionado',
  dim: '',
};

interface EdgeFocusParams {
  readonly edge: ProcessEdge;
  readonly focusId: string | null | undefined;
}

function focusOf({ edge, focusId }: EdgeFocusParams): EdgeFocus | undefined {
  if (!focusId) {
    return undefined;
  }
  if (edge.source === focusId) {
    return 'out';
  }
  return edge.target === focusId ? 'in' : 'dim';
}

/**
 * Conexões como aparecem no diagrama da execução: as do editor, sem o botão de inserir, com o traço reforçado e o
 * nome dizendo quando a execução já passou por elas. Com um bloco selecionado, as que saem dele e as que chegam nele
 * se destacam, cada uma com o traço dela, e as demais recuam: é o que mostra de onde se vem e para onde se vai.
 */
export function runEdges(params: RunEdgesParams): ProcessEdge[] {
  const { graph, takenEdges, focusId } = params;
  return displayEdges({ graph, issuesById: NO_ISSUES }).map((edge) => {
    const taken = takenEdges.has(edge.id);
    const focus = focusOf({ edge, focusId });
    const classes: string[] = [];
    const spoken = [edge.ariaLabel];
    if (taken) {
      classes.push('process-run-edge--taken');
      spoken.push(TAKEN_TEXT.toLowerCase());
    }
    if (focus) {
      classes.push(`process-run-edge--${focus}`);
    }
    if (focus === 'out' || focus === 'in') {
      spoken.push(FOCUS_TEXT[focus]);
    }
    return {
      ...edge,
      type: RUN_EDGE_TYPE,
      // NOTE: só os blocos se selecionam; a conexão segue alcançável pelo teclado, para o nome dela ser lido.
      selectable: false,
      className: classes.length > 0 ? classes.join(' ') : undefined,
      ariaLabel: spoken.join(', '),
      zIndex: focus === 'out' || focus === 'in' ? 1 : undefined,
    };
  });
}
