import { getSmoothStepPath, Position } from '@xyflow/react';

import { type EndSpot, endSpot, looseEndAnchor } from './anchored-ends';
import { drawnBlock } from './drawn-block-test-kit';
import { lineBetween } from './use-edge-line';

/** Um cartão de 200 por 80 com o canto de cima à esquerda em (100, 50). */
const CARD = drawnBlock({ id: 'card', x: 100, y: 50, width: 200, height: 80 });
const BOTTOM_HANDLE: EndSpot = { x: 200, y: 133, position: Position.Bottom };
const TOP_HANDLE: EndSpot = { x: 700, y: 397, position: Position.Top };
const LEFT_QUARTER = { side: 'left', at: 0.25 } as const;

describe('endSpot', () => {
  it('fica no ponto de ligação quando a ponta não foi presa', () => {
    expect(
      endSpot({ block: CARD, anchor: undefined, handle: BOTTOM_HANDLE }),
    ).toBe(BOTTOM_HANDLE);
  });

  it.each([
    ['top', 200, 50, Position.Top],
    ['right', 300, 90, Position.Right],
    ['bottom', 200, 130, Position.Bottom],
    ['left', 100, 90, Position.Left],
  ] as const)(
    'vai para o meio do lado %s e sai por ele',
    (side, x, y, position) => {
      expect(
        endSpot({
          block: CARD,
          anchor: { side, at: 0.5 },
          handle: BOTTOM_HANDLE,
        }),
      ).toEqual({ x, y, position });
    },
  );

  it('espera no ponto de ligação enquanto o bloco não foi medido', () => {
    const unmeasured = drawnBlock({ id: 'new', x: 0, y: 0 });

    expect(
      endSpot({
        block: unmeasured,
        anchor: LEFT_QUARTER,
        handle: BOTTOM_HANDLE,
      }),
    ).toBe(BOTTOM_HANDLE);
  });

  it('fica no ponto de ligação quando o bloco não existe mais', () => {
    expect(
      endSpot({
        block: undefined,
        anchor: LEFT_QUARTER,
        handle: BOTTOM_HANDLE,
      }),
    ).toBe(BOTTOM_HANDLE);
  });
});

describe('lineBetween', () => {
  it('desenha a conexão sem ponta presa com a mesma linha em degraus de antes', () => {
    const [path, x, y] = getSmoothStepPath({
      sourceX: BOTTOM_HANDLE.x,
      sourceY: BOTTOM_HANDLE.y,
      sourcePosition: BOTTOM_HANDLE.position,
      targetX: TOP_HANDLE.x,
      targetY: TOP_HANDLE.y,
      targetPosition: TOP_HANDLE.position,
    });

    const line = lineBetween({ source: BOTTOM_HANDLE, target: TOP_HANDLE });

    expect(line.path).toBe(path);
    expect(line.label).toEqual({ x, y });
  });
});

describe('looseEndAnchor', () => {
  const VIEWPORT = { x: 20, y: -10, zoom: 2 };
  const HANDLE = { x: 200, y: 50 };

  /** O ponteiro na tela, com o canvas deslocado e ampliado, sobre um ponto do canvas. */
  function pointerOver(x: number, y: number) {
    return {
      x: x * VIEWPORT.zoom + VIEWPORT.x,
      y: y * VIEWPORT.zoom + VIEWPORT.y,
    };
  }

  it('acha o lugar da borda sob o ponteiro com o canvas deslocado e ampliado', () => {
    expect(
      looseEndAnchor({
        block: CARD,
        handle: HANDLE,
        pointer: pointerOver(100, 70),
        viewport: VIEWPORT,
      }),
    ).toEqual(LEFT_QUARTER);
  });

  it('não escolhe lugar sobre o ponto de ligação', () => {
    expect(
      looseEndAnchor({
        block: CARD,
        handle: HANDLE,
        pointer: pointerOver(HANDLE.x, HANDLE.y),
        viewport: VIEWPORT,
      }),
    ).toBeUndefined();
  });

  it.each([
    ['sem bloco sob a ponta', null, HANDLE],
    ['sem ponto de ligação', CARD, null],
    [
      'com o bloco ainda sem medida',
      drawnBlock({ id: 'new', x: 100, y: 50 }),
      HANDLE,
    ],
  ])('não escolhe lugar %s', (_state, block, handle) => {
    expect(
      looseEndAnchor({
        block,
        handle,
        pointer: pointerOver(100, 70),
        viewport: VIEWPORT,
      }),
    ).toBeUndefined();
  });
});
