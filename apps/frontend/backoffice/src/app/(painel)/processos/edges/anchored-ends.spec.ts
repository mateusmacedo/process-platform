import { getSmoothStepPath, Position } from '@xyflow/react';

import { type EndSpot, endSpot, looseEndAnchor } from './anchored-ends';
import { drawnBlock } from './drawn-block-test-kit';
import { lineBetween } from './use-edge-line';

/** Um cartão de 200 por 80 com o canto de cima à esquerda em (100, 50). */
const CARD = drawnBlock({ id: 'card', x: 100, y: 50, width: 200, height: 80 });
/** A caixa nominal de um evento e de um desvio, com o centro em (330, 128). */
const NOMINAL_BOX = { x: 240, y: 96, width: 180, height: 64 } as const;
const START = drawnBlock({ id: 'start', type: 'start', ...NOMINAL_BOX });
const SPLIT = drawnBlock({ id: 'split', type: 'decision', ...NOMINAL_BOX });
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

  it.each([
    ['top', 330, 108, Position.Top],
    ['right', 350, 128, Position.Right],
    ['bottom', 330, 148, Position.Bottom],
    ['left', 310, 128, Position.Left],
  ] as const)(
    'no evento, toca a circunferência no meio de %s, e não a caixa do bloco',
    (side, x, y, position) => {
      expect(
        endSpot({
          block: START,
          anchor: { side, at: 0.5 },
          handle: BOTTOM_HANDLE,
        }),
      ).toEqual({ x, y, position });
    },
  );

  it.each([
    ['top', 0.25, 316, 114, Position.Top],
    ['right', 0.75, 344, 142, Position.Right],
    ['left', 0.5, 302, 128, Position.Left],
  ] as const)(
    'no desvio, toca a borda do losango, em %s a %s',
    (side, at, x, y, position) => {
      expect(
        endSpot({
          block: SPLIT,
          anchor: { side, at },
          handle: BOTTOM_HANDLE,
        }),
      ).toEqual({ x, y, position });
    },
  );

  it('acompanha o losango que cresceu com as saídas', () => {
    const branches = ['a', 'b', 'c', 'd', 'e', 'f'].map((id) => ({
      id,
      label: id,
    }));
    const wide = { ...SPLIT, data: { label: 'Valor?', branches } };

    expect(
      endSpot({
        block: wide,
        anchor: { side: 'left', at: 0.5 },
        handle: BOTTOM_HANDLE,
      }),
    ).toEqual({ x: 282, y: 128, position: Position.Left });
  });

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

  it('acha o lugar na borda do losango, e não na da caixa do bloco', () => {
    const dropAt = (x: number, y: number) =>
      looseEndAnchor({
        block: SPLIT,
        handle: { x: 330, y: 100 },
        pointer: pointerOver(x, y),
        viewport: VIEWPORT,
      });

    expect(dropAt(316, 114)).toEqual({ side: 'top', at: 0.25 });
    expect(dropAt(240, 128)).toBeUndefined();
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
