import { render, screen } from '@testing-library/react';
import { useState } from 'react';

import type { ActivityChoices } from '../activity-choices';
import { ActivityChoicesProvider } from '../activity-choices-context';
import { readyChoices } from '../activity-choices-test-kit';
import { DeclarationsProvider } from '../declarations-context';
import type { BlockData } from '../model/blocks';
import { SERVICE_DECLARATIONS } from '../model/declarations-test-kit';
import type { ProcessIssue } from '../model/issues';
import { block } from '../model/test-graph';
import {
  type ProcessGraph,
  type ProcessNode,
  toProcessGraph,
} from '../process-graph';
import { BlockFields } from './block-fields';
import {
  type PanelCommandsMock,
  panelCommandsMock,
} from './panel-commands-test-kit';

interface HarnessProps {
  readonly graph: ProcessGraph;
  readonly initial: ProcessNode;
  readonly issues: readonly ProcessIssue[];
  readonly choices: ActivityChoices;
  readonly commands: PanelCommandsMock;
}

function Harness({
  graph,
  initial,
  issues,
  choices,
  commands,
}: Readonly<HarnessProps>) {
  const [node, setNode] = useState(initial);
  commands.updateBlock.mockImplementation(({ patch }) =>
    setNode((current) => ({
      ...current,
      data: { ...current.data, ...patch },
    })),
  );
  return (
    <DeclarationsProvider value={SERVICE_DECLARATIONS}>
      <ActivityChoicesProvider value={choices}>
        <BlockFields
          node={node}
          graph={graph}
          lanes={[]}
          issues={issues}
          commands={commands}
        />
      </ActivityChoicesProvider>
    </DeclarationsProvider>
  );
}

export interface OpenBlockFieldsParams {
  readonly type: string;
  readonly data?: Partial<BlockData>;
  readonly issues?: readonly ProcessIssue[];
  readonly choices?: ActivityChoices;
}

/** Os campos de um bloco `n`, num processo com interfaces de serviço; cada mudança volta para a tela, como no editor. */
export function openBlockFields(
  params: OpenBlockFieldsParams,
): PanelCommandsMock {
  const { type, data, issues = [], choices = readyChoices() } = params;
  const commands = panelCommandsMock();
  const graph = toProcessGraph({
    nodes: [block({ id: 'n', type, data: { label: 'Pedido', ...data } })],
    edges: [],
  });
  const [initial] = graph.nodes;
  render(
    <Harness
      graph={graph}
      initial={initial}
      issues={issues}
      choices={choices}
      commands={commands}
    />,
  );
  return commands;
}

export const operationSelect = () =>
  screen.getByRole<HTMLSelectElement>('combobox', {
    name: 'Operação do serviço',
  });

export const HTTP_ID = 'http.request.v2';
export const EMAIL_ID = 'email.send.v1';
