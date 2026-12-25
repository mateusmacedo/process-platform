import { render } from '@testing-library/react';
import { Position } from '@xyflow/react';

import { CanvasActionsProvider } from './canvas-actions';
import { ProcessConnectionLine } from './connection-line';

type ConnectionLineProps = Parameters<typeof ProcessConnectionLine>[0];

const REFUSAL = 'Conexão recusada: já existe a mesma conexão.';

/** A linha arrastada sobre um ponto que aceita, sobre um que recusa ou sobre nenhum. */
function renderLine(connectionStatus: 'valid' | 'invalid' | null) {
  const props = {
    fromX: 0,
    fromY: 0,
    fromPosition: Position.Bottom,
    toX: 50,
    toY: 80,
    toPosition: Position.Top,
    connectionStatus,
    fromNode: { id: 'a' },
    fromHandle: { id: 'out', type: 'source' },
    toNode: { id: 'b' },
    toHandle: { id: 'in', type: 'target' },
  } as unknown as ConnectionLineProps;
  const { container } = render(
    <CanvasActionsProvider
      value={{
        openSubprocess: vi.fn(),
        requestInsertOnEdge: vi.fn(),
        explainConnection: () => REFUSAL,
      }}
    >
      <svg>
        <title>linha</title>
        <ProcessConnectionLine {...props} />
      </svg>
    </CanvasActionsProvider>,
  );
  return container;
}

describe('ProcessConnectionLine: traço', () => {
  it.each([
    ['sobre um ponto que aceita', 'valid', 'valid'],
    ['sobre um ponto que recusa', 'invalid', 'invalid'],
    ['fora de qualquer ponto', null, 'idle'],
  ] as const)(
    'é contínua e termina na seta cheia, da cor da linha, %s',
    (_place, connectionStatus, state) => {
      const container = renderLine(connectionStatus);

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
    expect(renderLine('invalid').querySelector('text')?.textContent).toBe(
      REFUSAL,
    );
    expect(renderLine('valid').querySelector('text')).toBeNull();
  });
});
