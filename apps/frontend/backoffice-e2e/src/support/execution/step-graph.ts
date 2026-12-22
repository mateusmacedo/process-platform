import type { JsonObject } from './records';

const STEP_REF_SEPARATOR = '/';

export interface GraphNode {
  readonly id: string;
  readonly type: string;
  readonly parentId?: string;
  readonly data: JsonObject;
}

interface Graph {
  readonly nodes: readonly GraphNode[];
}

function graphOf(value: unknown): Graph {
  const graph = (value ?? {}) as JsonObject;
  const nodes = Array.isArray(graph.nodes) ? graph.nodes : [];
  return { nodes: nodes as readonly GraphNode[] };
}

export interface StepFormParams {
  /** O desenho da versão publicada em que a execução corre. */
  readonly document: JsonObject;
  readonly step: string;
}

export interface NodeAt {
  readonly graph: Graph;
  readonly node: GraphNode;
}

/** O bloco do endereço da etapa, descendo pelos canvases internos dos subprocessos (`data.process`). */
export function nodeAt({ document, step }: StepFormParams): NodeAt {
  let graph = graphOf(document.graph);
  let found: GraphNode | undefined;
  for (const id of step.split(STEP_REF_SEPARATOR)) {
    if (found !== undefined) {
      graph = graphOf(found.data.process);
    }
    found = graph.nodes.find((node) => node.id === id);
    if (found === undefined) {
      throw new Error(
        `O roteiro do e2e cita a etapa ${step}, que não existe no desenho.`,
      );
    }
  }
  if (found === undefined) {
    throw new Error('O roteiro do e2e cita uma etapa sem endereço.');
  }
  return { graph, node: found };
}

export function textOf(value: unknown): string {
  return typeof value === 'string' ? value : '';
}
