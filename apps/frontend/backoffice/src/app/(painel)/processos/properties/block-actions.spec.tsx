import { fireEvent, render, screen, within } from '@testing-library/react';

import type { GraphNode } from '../model/blocks';
import { block } from '../model/test-graph';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { BlockActions } from './block-actions';
import { panelCommandsMock } from './panel-commands-test-kit';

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
        eventDefinitions: [{ id: 'd', type: 'timer', timeDuration: 'P3D' }],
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
  const commands = panelCommandsMock();
  render(
    <BlockActions node={node} graph={graph} lanes={[]} commands={commands} />,
  );
  return commands;
}

describe('BlockActions', () => {
  it('diz a que etapa o evento de borda está preso e leva a seleção a ela', () => {
    const commands = renderActions('late');

    expect(screen.getByText('Preso à etapa:')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Aprovar a compra' }));

    expect(commands.focusBlock).toHaveBeenCalledWith('approve');
  });

  it('lista os eventos de borda da etapa com o gatilho de cada um, na ordem em que estão na borda', () => {
    renderActions('approve');

    const list = screen.getByRole('region', {
      name: 'Eventos de borda desta etapa',
    });
    const items = within(list).getAllByRole('listitem');

    expect(items.map((item) => item.textContent)).toEqual([
      'Sem resposta · Tempo: após 3 dias',
      'Sistema fora do ar · Erro técnico',
    ]);
  });

  it('leva a seleção ao evento escolhido na lista da etapa', () => {
    const commands = renderActions('approve');

    fireEvent.click(screen.getByRole('button', { name: 'Sistema fora do ar' }));

    expect(commands.focusBlock).toHaveBeenCalledWith('broken');
  });

  it('não mostra a lista na etapa sem evento de borda, que ainda pode ganhar um', () => {
    const commands = renderActions('pay');

    expect(screen.queryByText('Eventos de borda desta etapa')).toBeNull();
    expect(screen.queryByText('Preso à etapa:')).toBeNull();
    fireEvent.click(
      screen.getByRole('button', { name: 'Adicionar evento de borda' }),
    );
    expect(commands.addException).toHaveBeenCalledWith('pay');
  });

  it('não inventa dona para o evento solto', () => {
    renderActions('loose');

    expect(screen.queryByText('Preso à etapa:')).toBeNull();
  });
});
