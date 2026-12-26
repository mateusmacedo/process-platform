import { fireEvent, render, screen } from '@testing-library/react';
import type { ProcessIssue } from '../model/issues';
import { block, link } from '../model/test-graph';
import { toProcessGraph } from '../process-graph';
import { panelCommandsMock } from './panel-commands-test-kit';
import { PropertiesPanel } from './properties-panel';

const GRAPH = toProcessGraph({
  nodes: [
    block({ id: 'loja', type: 'start', data: { label: 'Loja' } }),
    block({ id: 'site', type: 'start', data: { label: 'Site' } }),
    block({ id: 'decisao', type: 'event-gateway', data: { label: 'Corrida' } }),
    block({ id: 'espera', type: 'wait-event', data: { label: 'Resposta' } }),
  ],
  edges: [
    link({ source: 'loja', target: 'decisao' }),
    link({ source: 'site', target: 'decisao' }),
    link({ source: 'decisao', target: 'espera' }),
  ],
});

interface IssueCase {
  readonly code: string;
  readonly nodeId: string;
  readonly severity?: ProcessIssue['severity'];
}

function openWith({ code, nodeId, severity = 'error' }: IssueCase) {
  const commands = panelCommandsMock();
  const issue: ProcessIssue = {
    key: `${code}:${nodeId}`,
    severity,
    nodeId,
    message: `O texto do serviço para ${code}.`,
  };
  render(
    <PropertiesPanel
      graph={{
        nodes: GRAPH.nodes.map((node) => ({
          ...node,
          selected: node.id === nodeId,
        })),
        edges: GRAPH.edges,
      }}
      lanes={[]}
      issues={[issue]}
      commands={commands}
    />,
  );
  return { commands, issue };
}

describe('problemas da Decisão por evento e dos vários Inícios', () => {
  it.each<IssueCase>([
    { code: 'event-gateway-outputs', nodeId: 'decisao' },
    { code: 'event-gateway-mixed-messages', nodeId: 'decisao' },
    { code: 'event-gateway-target', nodeId: 'espera' },
    { code: 'event-gateway-target-boundary', nodeId: 'espera' },
    { code: 'event-gateway-target-deadline', nodeId: 'espera' },
    { code: 'event-gateway-repeated-event', nodeId: 'espera' },
    { code: 'multiple-starts', nodeId: 'site', severity: 'warning' },
  ])(
    'mostra nas propriedades do bloco o texto de $code, que leva ao bloco',
    (item) => {
      const { commands, issue } = openWith(item);

      fireEvent.click(
        screen.getByRole('button', { name: new RegExp(issue.message) }),
      );

      expect(commands.focusIssue).toHaveBeenCalledWith(issue);
    },
  );
});
