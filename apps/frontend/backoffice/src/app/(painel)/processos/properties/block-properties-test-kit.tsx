import { render } from '@testing-library/react';
import type { Graph } from '../model/blocks';
import { LANE_WIDTH, type Lane } from '../model/document';
import type { ProcessIssue } from '../model/issues';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { BlockProperties } from './block-properties';
import {
  type PanelCommandsMock,
  panelCommandsMock,
} from './panel-commands-test-kit';

export const defaultLanes: readonly Lane[] = [
  { id: 'legal', name: 'Jurídico', width: LANE_WIDTH },
];

export interface RenderParams {
  readonly graph: Graph;
  readonly nodeId: string;
  readonly issues?: readonly ProcessIssue[];
  /** Raias do processo; o padrão tem uma, e a lista vazia mostra o painel de um processo sem raias. */
  readonly lanes?: readonly Lane[];
}

export function renderBlock(params: RenderParams): PanelCommandsMock {
  const { graph, nodeId, issues = [], lanes = defaultLanes } = params;
  const processGraph = toProcessGraph(graph);
  const node = processGraph.nodes.find(
    (candidate) => candidate.id === nodeId,
  ) as ProcessNode;
  const commands = panelCommandsMock();
  render(
    <BlockProperties
      node={node}
      graph={processGraph}
      lanes={lanes}
      issues={issues}
      commands={commands}
    />,
  );
  return commands;
}
