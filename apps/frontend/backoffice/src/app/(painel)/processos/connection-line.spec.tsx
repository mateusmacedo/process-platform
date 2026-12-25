import { render } from '@testing-library/react';
import { Position, ReactFlowProvider } from '@xyflow/react';

import { CanvasActionsProvider } from './canvas-actions';
import { ProcessConnectionLine } from './connection-line';
import { drawnBlock } from './edges/drawn-block-test-kit';
import { ReconnectingEdgeProvider } from './edges/reconnecting-edge-context';
import type { Point } from './model/blocks';
import type { ProcessEdge } from './process-graph';

type ConnectionLineProps = Parameters<typeof ProcessConnectionLine>[0];

const REFUSAL = 'Conexão recusada: já existe a mesma conexão.';
/** O ponto de entrada do bloco `b`, no meio do lado de cima. */
const TO_HANDLE: Point = { x: 500, y: 300 };

interface RenderLineParams {
  readonly status: 'valid' | 'invalid' | null;
  /** Onde o ponteiro está; o padrão é o ponto de entrada. */
  readonly pointer?: Point;
  /** A conexão que está mudando de ponta; sem ela, a conexão é nova. */
  readonly reconnecting?: ProcessEdge;
}

/** A linha que sai de `a`, um cartão em (0, 0), sobre `b`, outro em (400, 300), os dois de 200 por 80. */
function renderLine({
  status,
  pointer = TO_HANDLE,
  reconnecting,
}: RenderLineParams) {
  const to = status === 'valid' ? TO_HANDLE : pointer;
  const props = {
    fromX: 100,
    fromY: 80,
    fromPosition: Position.Bottom,
    toX: to.x,
    toY: to.y,
    toPosition: Position.Top,
    connectionStatus: status,
    pointer,
    fromNode: drawnBlock({ id: 'a', x: 0, y: 0, width: 200, height: 80 }),
    fromHandle: { id: 'out', type: 'source' },
    toNode: drawnBlock({ id: 'b', x: 400, y: 300, width: 200, height: 80 }),
    toHandle: { id: 'in', type: 'target', ...TO_HANDLE },
  } as unknown as ConnectionLineProps;
  const { container } = render(
    <ReactFlowProvider>
      <CanvasActionsProvider
        value={{
          openSubprocess: vi.fn(),
          requestInsertOnEdge: vi.fn(),
          explainConnection: () => REFUSAL,
        }}
      >
        <ReconnectingEdgeProvider value={reconnecting ?? null}>
          <svg>
            <title>linha</title>
            <ProcessConnectionLine {...props} />
          </svg>
        </ReconnectingEdgeProvider>
      </CanvasActionsProvider>
    </ReactFlowProvider>,
  );
  return container;
}

function pathOf(container: HTMLElement): string {
  const line = container.querySelector('.process-connection-line');
  return line?.getAttribute('d') ?? '';
}

describe('ProcessConnectionLine: traço', () => {
  it.each([
    ['sobre um ponto que aceita', 'valid', 'valid'],
    ['sobre um ponto que recusa', 'invalid', 'invalid'],
    ['fora de qualquer ponto', null, 'idle'],
  ] as const)(
    'é contínua e termina na seta cheia, da cor da linha, %s',
    (_place, status, state) => {
      const container = renderLine({ status });

      const line = container.querySelector('.process-connection-line');
      const marker = container.querySelector('marker');
      const arrow = marker?.querySelector('path');

      expect(line?.getAttribute('marker-end')).toBe(`url('#${marker?.id}')`);
      expect(line?.getAttribute('stroke-dasharray')).toBeNull();
      expect(
        line?.classList.contains(`process-connection-line--${state}`),
      ).toBe(true);
      expect(
        arrow?.classList.contains(`process-connection-arrow--${state}`),
      ).toBe(true);
    },
  );

  it('escreve o motivo ao lado da ponta só quando o ponto recusa', () => {
    const refused = renderLine({ status: 'invalid' });
    const accepted = renderLine({ status: 'valid' });

    expect(refused.querySelector('text')?.textContent).toBe(REFUSAL);
    expect(accepted.querySelector('text')).toBeNull();
  });
});

describe('ProcessConnectionLine: pontas presas na borda', () => {
  const reconnecting: ProcessEdge = {
    id: 'a-b',
    source: 'a',
    target: 'b',
    data: { anchors: { source: { side: 'right', at: 0.5 } } },
  };

  it('vai de um ponto de ligação ao outro quando ninguém escolheu lugar', () => {
    const path = pathOf(renderLine({ status: 'valid' }));

    expect(path).toMatch(/^M100 80/);
    expect(path).toMatch(/L500 300$/);
  });

  it('gruda na borda que aceita, no lugar sob o ponteiro', () => {
    const path = pathOf(
      renderLine({ status: 'valid', pointer: { x: 398, y: 320 } }),
    );

    expect(path).toMatch(/L400 320$/);
  });

  it('segue o ponteiro sem grudar na borda que recusa', () => {
    const path = pathOf(
      renderLine({ status: 'invalid', pointer: { x: 398, y: 320 } }),
    );

    expect(path).toMatch(/L398 320$/);
  });

  it('sai de onde a ponta parada já estava presa', () => {
    const path = pathOf(renderLine({ status: null, reconnecting }));

    expect(path).toMatch(/^M200 40/);
  });
});
