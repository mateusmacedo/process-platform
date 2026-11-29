import { fireEvent, render, screen, within } from '@testing-library/react';

import type { GraphNode } from '../model/blocks';
import { block } from '../model/test-graph';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { BlockActions } from './block-actions';
import type { PanelCommands } from './panel-commands';

function commandsMock() {
  return {
    updateBlock: vi.fn(),
    addBranch: vi.fn(),
    renameBranch: vi.fn(),
    updateBranch: vi.fn(),
    removeBranch: vi.fn(),
    addStepField: vi.fn(),
    updateStepField: vi.fn(),
    removeStepField: vi.fn(),
    addMapping: vi.fn(),
    updateMapping: vi.fn(),
    removeMapping: vi.fn(),
    updateEdgeLabel: vi.fn(),
    duplicateSelected: vi.fn(),
    deleteSelected: vi.fn(),
    convert: vi.fn(),
    addException: vi.fn(),
    moveToLane: vi.fn(),
    openSubprocess: vi.fn(),
    requestInsertOnEdge: vi.fn(),
    focusIssue: vi.fn(),
    focusBlock: vi.fn(),
    setDefaultBranch: vi.fn(),
  } satisfies PanelCommands;
}

interface AttachedParams {
  readonly id: string;
  readonly label: string;
  /** Posição na borda da etapa dona; a lista sai da direita para a esquerda. */
  readonly x: number;
  readonly data?: Partial<GraphNode['data']>;
}

function attached({ id, label, x, data }: AttachedParams): GraphNode {
  return {
    ...block({ id, type: 'exception', data: { ...data, label } }),
    parentId: 'approve',
    position: { x, y: 44 },
  };
}

const graph = toProcessGraph({
  nodes: [
    block({
      id: 'approve',
      type: 'approval',
      data: { label: 'Aprovar a compra' },
    }),
    attached({
      id: 'late',
      label: 'Sem resposta',
      x: 100,
      data: {
        exceptionTrigger: 'timeout',
        timeout: { amount: 3, unit: 'days' },
      },
    }),
    attached({ id: 'broken', label: 'Sistema fora do ar', x: 60 }),
    block({ id: 'pay', type: 'task', data: { label: 'Pagar' } }),
    block({ id: 'loose', type: 'exception', data: { label: 'Solta' } }),
  ],
  edges: [],
});

function renderActions(nodeId: string) {
  const node = graph.nodes.find(
    (candidate) => candidate.id === nodeId,
  ) as ProcessNode;
  const commands = commandsMock();
  render(
    <BlockActions node={node} graph={graph} lanes={[]} commands={commands} />,
  );
  return commands;
}

describe('BlockActions', () => {
  it('diz a que etapa a exceção está presa e leva a seleção a ela', () => {
    const commands = renderActions('late');

    expect(screen.getByText('Presa à etapa:')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Aprovar a compra' }));

    expect(commands.focusBlock).toHaveBeenCalledWith('approve');
  });

  it('lista as exceções da etapa com o gatilho de cada uma, na ordem em que estão na borda', () => {
    renderActions('approve');

    const list = screen.getByRole('region', { name: 'Exceções desta etapa' });
    const items = within(list).getAllByRole('listitem');

    expect(items.map((item) => item.textContent)).toEqual([
      'Sem resposta · Tempo esgotado, após 3 dias',
      'Sistema fora do ar · Erro técnico',
    ]);
  });

  it('leva a seleção à exceção escolhida na lista da etapa', () => {
    const commands = renderActions('approve');

    fireEvent.click(screen.getByRole('button', { name: 'Sistema fora do ar' }));

    expect(commands.focusBlock).toHaveBeenCalledWith('broken');
  });

  it('não mostra a lista na etapa sem exceção', () => {
    renderActions('pay');

    expect(screen.queryByText('Exceções desta etapa')).toBeNull();
    expect(screen.queryByText('Presa à etapa:')).toBeNull();
  });

  it('não inventa dona para a exceção solta', () => {
    renderActions('loose');

    expect(screen.queryByText('Presa à etapa:')).toBeNull();
  });
});
