import { render } from '@testing-library/react';
import type { StepField } from '@/shared/process/fields';
import type { Graph, GraphNode } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import { block, link } from '../model/test-graph';
import { dataIssues } from '../model/validation-data';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { BlockProperties } from './block-properties';
import {
  type PanelCommandsMock,
  panelCommandsMock,
} from './panel-commands-test-kit';

export const amount: StepField = {
  id: 'f-valor',
  label: 'Valor',
  type: 'number',
  required: true,
};
export const origin: StepField = {
  id: 'f-origem',
  label: 'Origem',
  type: 'choice',
  required: false,
  options: ['Loja', 'Site'],
};
export const urgent: StepField = {
  id: 'f-urgente',
  label: 'Urgente',
  type: 'checkbox',
  required: false,
};

export const order = block({
  id: 'pedido',
  type: 'human-task',
  data: { label: 'Pedido', fields: [amount, origin, urgent] },
});

/** Canvas com o Início, o pedido e o bloco em teste, nessa ordem do fluxo. */
export function flowWith(subject: GraphNode): Graph {
  return {
    nodes: [block({ id: 'start', type: 'start' }), order, subject],
    edges: [
      link({ source: 'start', target: 'pedido' }),
      link({ source: 'pedido', target: subject.id }),
    ],
  };
}

export interface RenderParams {
  readonly graph: Graph;
  readonly nodeId: string;
  readonly owner?: GraphNode;
}

export function renderBlock(params: RenderParams): PanelCommandsMock {
  const { graph, nodeId, owner } = params;
  const processGraph = toProcessGraph(graph);
  const node = processGraph.nodes.find(
    (candidate) => candidate.id === nodeId,
  ) as ProcessNode;
  const issues: readonly ProcessIssue[] = dataIssues({ graph }).filter(
    (issue) => issue.nodeId === nodeId,
  );
  const commands = panelCommandsMock();
  render(
    <BlockProperties
      node={node}
      graph={processGraph}
      lanes={[]}
      issues={issues}
      commands={commands}
      owner={owner}
    />,
  );
  return commands;
}

export function decision(high?: string): GraphNode {
  return block({
    id: 'decisao',
    type: 'decision',
    data: {
      label: 'Valor alto?',
      automatic: true,
      branches: [
        { id: 'alto', label: 'Alto', condition: high },
        { id: 'baixo', label: 'Baixo' },
      ],
      defaultBranchId: 'baixo',
    },
  });
}
