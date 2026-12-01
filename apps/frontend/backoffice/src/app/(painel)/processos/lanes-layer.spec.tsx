import { fireEvent, render, screen } from '@testing-library/react';
import { ReactFlow } from '@xyflow/react';

import { LanesLayer } from './lanes-layer';
import { LANE_WIDTH, type Lane } from './model/document';
import { mockReactFlow } from './react-flow-test-setup';

mockReactFlow();

const lanes: readonly Lane[] = [
  { id: 'sales', name: 'Vendas', width: LANE_WIDTH },
  { id: 'finance', name: 'Financeiro', width: 320 },
];

function renderLayer(onResizeLane?: (change: unknown) => void) {
  render(
    <div style={{ width: 800, height: 600 }}>
      <ReactFlow nodes={[]} edges={[]}>
        <LanesLayer lanes={lanes} onResizeLane={onResizeLane} />
      </ReactFlow>
    </div>,
  );
}

describe('LanesLayer', () => {
  it('desenha uma coluna por raia, com o nome dela', async () => {
    renderLayer();

    expect(await screen.findByText('Vendas')).toBeTruthy();
    expect(screen.getByText('Financeiro')).toBeTruthy();
  });

  it('não tem alça quando ninguém recebe o pedido de largura', async () => {
    renderLayer();
    await screen.findByText('Vendas');

    expect(screen.queryByRole('separator')).toBeNull();
  });

  it('pede a largura nova a cada movimento do arraste da borda', async () => {
    const onResizeLane = vi.fn();
    renderLayer(onResizeLane);
    const handle = await screen.findByRole('separator', {
      name: 'Largura da raia Vendas',
    });

    fireEvent.pointerDown(handle, { clientX: 256, pointerId: 1 });
    fireEvent.pointerMove(handle, { clientX: 300, pointerId: 1 });
    fireEvent.pointerMove(handle, { clientX: 240, pointerId: 1 });
    fireEvent.pointerUp(handle, { clientX: 240, pointerId: 1 });
    fireEvent.pointerMove(handle, { clientX: 400, pointerId: 1 });

    expect(onResizeLane.mock.calls).toEqual([
      [{ laneId: 'sales', width: 300 }],
      [{ laneId: 'sales', width: 240 }],
    ]);
  });

  it('muda a largura pelo teclado, um passo da grade por vez', async () => {
    const onResizeLane = vi.fn();
    renderLayer(onResizeLane);
    const handle = await screen.findByRole('separator', {
      name: 'Largura da raia Financeiro',
    });

    expect(handle.getAttribute('aria-valuenow')).toBe('320');
    fireEvent.keyDown(handle, { key: 'ArrowRight' });
    fireEvent.keyDown(handle, { key: 'ArrowLeft' });
    fireEvent.keyDown(handle, { key: 'Enter' });

    expect(onResizeLane.mock.calls).toEqual([
      [{ laneId: 'finance', width: 336 }],
      [{ laneId: 'finance', width: 304 }],
    ]);
  });
});
