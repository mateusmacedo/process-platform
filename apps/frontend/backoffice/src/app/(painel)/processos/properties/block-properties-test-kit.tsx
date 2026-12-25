import { render } from '@testing-library/react';
import { type ActivityChoices, NO_ACTIVITY_CHOICES } from '../activity-choices';
import { ActivityChoicesProvider } from '../activity-choices-context';
import { BlockCatalogProvider } from '../block-catalog-context';
import { SERVICE_BLOCK_CATALOG } from '../block-catalog-test-kit';
import { DeclarationsProvider } from '../declarations-context';
import type { Graph } from '../model/blocks';
import { type Declarations, EMPTY_DECLARATIONS } from '../model/declarations';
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
  /** O catálogo de atividades e as conexões do espaço; por padrão, nenhum dos dois. */
  readonly choices?: ActivityChoices;
  /** As definições do processo; por padrão, nenhuma. */
  readonly declarations?: Declarations;
}

export function renderBlock(params: RenderParams): PanelCommandsMock {
  const {
    graph,
    nodeId,
    issues = [],
    lanes = defaultLanes,
    choices = NO_ACTIVITY_CHOICES,
    declarations = EMPTY_DECLARATIONS,
  } = params;
  const processGraph = toProcessGraph(graph);
  const node = processGraph.nodes.find(
    (candidate) => candidate.id === nodeId,
  ) as ProcessNode;
  const commands = panelCommandsMock();
  render(
    <BlockCatalogProvider value={SERVICE_BLOCK_CATALOG}>
      <ActivityChoicesProvider value={choices}>
        <DeclarationsProvider value={declarations}>
          <BlockProperties
            node={node}
            graph={processGraph}
            lanes={lanes}
            issues={issues}
            commands={commands}
          />
        </DeclarationsProvider>
      </ActivityChoicesProvider>
    </BlockCatalogProvider>,
  );
  return commands;
}
