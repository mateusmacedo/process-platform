import type { Declarations } from '../model/declarations';
import {
  DATA_EDGE_CLASS,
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

/** Quanto sobe a conexão com a etiqueta "Sai" ou "Chega", para ficar sobre as que se cruzam com ela. */
export const FOCUSED_EDGE_LAYER = 1;

/** O diagrama da execução não valida o desenho: nenhum bloco ou conexão aparece com problema. */
export const NO_ISSUES: DisplayEdgesParams['issuesById'] = new Map();

export interface RunNodesParams {
  readonly nodes: readonly ProcessNode[];
  readonly marks: ReadonlyMap<string, RunMark>;
  /** As definições da versão, que dizem se um objeto de dados é uma lista. */
  readonly declarations?: Declarations;
}

/**
 * Blocos como aparecem no diagrama da execução: os do editor, com a moldura da marca e o estado dito no nome para o
 * leitor de tela. Bloco sem marca fica como no editor.
 */
export function runNodes(params: RunNodesParams): ProcessNode[] {
  const { nodes, marks, declarations } = params;
  return displayNodes(nodes, declarations).map((node) => {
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

/** O sentido da conexão que toca o bloco selecionado. */
export type FocusSide = 'out' | 'in';

/** Como a conexão aparece em relação ao bloco selecionado. */
type EdgeFocus = FocusSide | 'dim';

export interface FocusWords {
  /** A etiqueta sobre a linha. */
  readonly tag: string;
  /** O que o nome da conexão ganha para o leitor de tela. */
  readonly spoken: string;
}

/** O que diz o sentido da conexão que toca o bloco selecionado, no diagrama e na legenda dele. */
export const FOCUS_WORDS: Readonly<Record<FocusSide, FocusWords>> = {
  out: { tag: 'Sai', spoken: 'sai do bloco selecionado' },
  in: { tag: 'Chega', spoken: 'chega ao bloco selecionado' },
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

interface FocusedEdgeParams extends EdgeFocusParams {
  readonly isData: boolean;
}

/**
 * WHY: "Sai" e "Chega" falam do caminho, e o fluxo não passa pela ligação de dados: junto do bloco selecionado ela só
 * deixa de recuar.
 */
function edgeFocus(params: FocusedEdgeParams): EdgeFocus | undefined {
  const focus = focusOf(params);
  return params.isData && focus !== 'dim' ? undefined : focus;
}

/**
 * Conexões como aparecem no diagrama da execução: as do editor, sem o botão de inserir, com o traço reforçado e o
 * nome dizendo quando a execução já passou por elas. Com um bloco selecionado, as que saem dele e as que chegam nele
 * se destacam, cada uma com a etiqueta dela (`label`), e as demais recuam: é o que mostra de onde se vem e para onde se
 * vai.
 *
 * NOTE: só os blocos se selecionam; a conexão segue alcançável pelo teclado, para o nome dela ser lido.
 */
export function runEdges(params: RunEdgesParams): ProcessEdge[] {
  const { graph, takenEdges, focusId } = params;
  return displayEdges({ graph, issuesById: NO_ISSUES }).map((edge) => {
    const taken = takenEdges.has(edge.id);
    const isData = edge.className === DATA_EDGE_CLASS;
    const focus = edgeFocus({ edge, focusId, isData });
    const words = focus && focus !== 'dim' ? FOCUS_WORDS[focus] : undefined;
    const classes: string[] = isData ? [DATA_EDGE_CLASS] : [];
    const spoken = [edge.ariaLabel];
    if (taken) {
      classes.push('process-run-edge--taken');
      spoken.push(TAKEN_TEXT.toLowerCase());
    }
    if (focus) {
      classes.push(`process-run-edge--${focus}`);
    }
    if (words) {
      spoken.push(words.spoken);
    }
    return {
      ...edge,
      type: RUN_EDGE_TYPE,
      selectable: false,
      className: classes.length > 0 ? classes.join(' ') : undefined,
      label: words?.tag,
      ariaLabel: spoken.join(', '),
      zIndex: words ? FOCUSED_EDGE_LAYER : undefined,
    };
  });
}
