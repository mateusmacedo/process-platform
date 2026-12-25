import type { BlockKind, Point } from '../model/blocks';
import type { AnchorSide, EdgeAnchor } from '../model/edge-anchors';
import {
  anchorPoint,
  type BlockBox,
  type BlockOutline,
  BORDER_REACH,
  CARD_OUTLINE,
  CIRCLE_OUTLINE,
  DIAMOND_OUTLINE,
  droppedAnchor,
  nearestAnchor,
  outlineOf,
} from './anchor-point';

/** Um cartão de 200 por 80 com o canto de cima à esquerda em (100, 50). */
const CARD: BlockBox = { x: 100, y: 50, width: 200, height: 80 };
/** Um círculo de 40 com o centro em (20, 20). */
const CIRCLE: BlockBox = { x: 0, y: 0, width: 40, height: 40 };

interface Spot {
  readonly side: AnchorSide;
  readonly at: number;
  readonly x: number;
  readonly y: number;
}

function expectPoint(point: Point, expected: Point) {
  expect(point.x).toBeCloseTo(expected.x, 6);
  expect(point.y).toBeCloseTo(expected.y, 6);
}

interface PlaceParams {
  readonly box: BlockBox;
  readonly outline: BlockOutline;
  readonly spot: Spot;
}

function expectPlace({ box, outline, spot }: PlaceParams) {
  const { side, at } = spot;
  expectPoint(anchorPoint({ box, outline, anchor: { side, at } }), spot);
}

describe('outlineOf', () => {
  it.each<[BlockKind, BlockOutline]>([
    ['task', CARD_OUTLINE],
    ['subprocess', CARD_OUTLINE],
    ['decision', DIAMOND_OUTLINE],
    ['parallel-join', DIAMOND_OUTLINE],
    ['start', CIRCLE_OUTLINE],
    ['timer', CIRCLE_OUTLINE],
    ['end', CIRCLE_OUTLINE],
    ['exception', CIRCLE_OUTLINE],
  ])('dá a %s o contorno com que o canvas o desenha', (kind, outline) => {
    expect(outlineOf(kind)).toBe(outline);
  });
});

describe('anchorPoint no cartão', () => {
  it.each<Spot>([
    { side: 'top', at: 0.5, x: 200, y: 50 },
    { side: 'right', at: 0.5, x: 300, y: 90 },
    { side: 'bottom', at: 0.5, x: 200, y: 130 },
    { side: 'left', at: 0.5, x: 100, y: 90 },
    { side: 'top', at: 0.25, x: 150, y: 50 },
    { side: 'right', at: 0.75, x: 300, y: 110 },
    { side: 'bottom', at: 0.25, x: 150, y: 130 },
    { side: 'left', at: 0.25, x: 100, y: 70 },
  ])('cai na borda, em $side a $at', (spot) => {
    expectPlace({ box: CARD, outline: CARD_OUTLINE, spot });
  });

  it.each<Spot>([
    { side: 'top', at: 0, x: 100, y: 56 },
    { side: 'top', at: 1, x: 300, y: 56 },
    { side: 'bottom', at: 0, x: 100, y: 124 },
    { side: 'bottom', at: 1, x: 300, y: 124 },
    { side: 'left', at: 0, x: 106, y: 50 },
    { side: 'left', at: 1, x: 106, y: 130 },
    { side: 'right', at: 0, x: 294, y: 50 },
    { side: 'right', at: 1, x: 294, y: 130 },
  ])('acompanha o arredondado do canto, em $side a $at', (spot) => {
    expectPlace({ box: CARD, outline: CARD_OUTLINE, spot });
  });
});

describe('anchorPoint no canto maior que a metade do lado', () => {
  it('limita o raio à metade da altura, como o navegador', () => {
    const low: BlockBox = { x: 0, y: 0, width: 180, height: 40 };
    const rounded: BlockOutline = { shape: 'rectangle', radius: 32 };

    expectPlace({
      box: low,
      outline: rounded,
      spot: { side: 'left', at: 0.5, x: 0, y: 20 },
    });
    expectPlace({
      box: low,
      outline: rounded,
      spot: { side: 'top', at: 0, x: 0, y: 20 },
    });
  });
});

describe('anchorPoint no círculo', () => {
  it.each<Spot>([
    { side: 'top', at: 0.5, x: 20, y: 0 },
    { side: 'right', at: 0.5, x: 40, y: 20 },
    { side: 'bottom', at: 0.5, x: 20, y: 40 },
    { side: 'left', at: 0.5, x: 0, y: 20 },
    { side: 'top', at: 0, x: 0, y: 20 },
    { side: 'top', at: 1, x: 40, y: 20 },
    { side: 'left', at: 0, x: 20, y: 0 },
    { side: 'left', at: 1, x: 20, y: 40 },
  ])('cai na circunferência, em $side a $at', (spot) => {
    expectPlace({ box: CIRCLE, outline: CIRCLE_OUTLINE, spot });
  });

  it('fica à distância do raio em qualquer posição', () => {
    for (const at of [0.1, 0.25, 0.4, 0.6, 0.9]) {
      const { x, y } = anchorPoint({
        box: CIRCLE,
        outline: CIRCLE_OUTLINE,
        anchor: { side: 'bottom', at },
      });

      expect(Math.hypot(x - 20, y - 20)).toBeCloseTo(20, 6);
      expect(y).toBeGreaterThan(20);
    }
  });
});

describe('anchorPoint no losango', () => {
  it.each<Spot>([
    { side: 'top', at: 0.5, x: 200, y: 50 },
    { side: 'right', at: 0.5, x: 300, y: 90 },
    { side: 'bottom', at: 0.5, x: 200, y: 130 },
    { side: 'left', at: 0.5, x: 100, y: 90 },
  ])('toca o vértice no meio de $side', (spot) => {
    expectPlace({ box: CARD, outline: DIAMOND_OUTLINE, spot });
  });

  it.each<Spot>([
    { side: 'top', at: 0.25, x: 150, y: 70 },
    { side: 'top', at: 0.75, x: 250, y: 70 },
    { side: 'right', at: 0.75, x: 250, y: 110 },
    { side: 'bottom', at: 0.25, x: 150, y: 110 },
    { side: 'left', at: 0.25, x: 150, y: 70 },
  ])('cai no meio de um dos quatro lados, em $side a $at', (spot) => {
    expectPlace({ box: CARD, outline: DIAMOND_OUTLINE, spot });
  });

  it.each<Spot>([
    { side: 'top', at: 0, x: 100, y: 90 },
    { side: 'top', at: 1, x: 300, y: 90 },
    { side: 'left', at: 0, x: 200, y: 50 },
    { side: 'left', at: 1, x: 200, y: 130 },
  ])('chega aos vértices vizinhos nas pontas, em $side a $at', (spot) => {
    expectPlace({ box: CARD, outline: DIAMOND_OUTLINE, spot });
  });
});

describe('nearestAnchor', () => {
  interface NearestCase {
    readonly where: string;
    readonly point: Point;
    readonly anchor: EdgeAnchor;
  }

  it.each<NearestCase>([
    {
      where: 'sobre o lado de cima',
      point: { x: 150, y: 50 },
      anchor: { side: 'top', at: 0.25 },
    },
    {
      where: 'fora, à direita',
      point: { x: 309, y: 90 },
      anchor: { side: 'right', at: 0.5 },
    },
    {
      where: 'dentro, perto da base',
      point: { x: 250, y: 122 },
      anchor: { side: 'bottom', at: 0.75 },
    },
    {
      where: 'fora, à esquerda',
      point: { x: 95, y: 70 },
      anchor: { side: 'left', at: 0.25 },
    },
  ])('acha o lado e a posição do ponto $where', ({ point, anchor }) => {
    const nearest = nearestAnchor({
      box: CARD,
      outline: CARD_OUTLINE,
      point,
    });

    expect(nearest.anchor).toEqual(anchor);
  });

  it('guarda a posição em centésimos', () => {
    const { anchor } = nearestAnchor({
      box: CARD,
      outline: CARD_OUTLINE,
      point: { x: 166.6, y: 50 },
    });

    expect(anchor).toEqual({ side: 'top', at: 0.33 });
  });

  it('desfaz o caminho de ida nos três contornos', () => {
    const outlines = [CARD_OUTLINE, CIRCLE_OUTLINE, DIAMOND_OUTLINE];
    const anchors: readonly EdgeAnchor[] = [
      { side: 'top', at: 0.4 },
      { side: 'right', at: 0.6 },
      { side: 'bottom', at: 0.4 },
      { side: 'left', at: 0.6 },
    ];
    for (const outline of outlines) {
      for (const anchor of anchors) {
        const point = anchorPoint({ box: CIRCLE, outline, anchor });

        const nearest = nearestAnchor({ box: CIRCLE, outline, point });

        expect(nearest.anchor).toEqual(anchor);
        expect(nearest.distance).toBeCloseTo(0, 6);
      }
    }
  });

  it('escolhe o meio do lado do losango pelo lado de cima ou de baixo', () => {
    expect(
      nearestAnchor({
        box: CARD,
        outline: DIAMOND_OUTLINE,
        point: { x: 150, y: 70 },
      }).anchor,
    ).toEqual({ side: 'top', at: 0.25 });
  });
});

describe('droppedAnchor', () => {
  const TOP_HANDLE: Point = { x: 200, y: 50 };

  function dropAt(point: Point) {
    return droppedAnchor({
      box: CARD,
      outline: CARD_OUTLINE,
      point,
      handle: TOP_HANDLE,
    });
  }

  it('prende a ponta solta na borda, longe do ponto de ligação', () => {
    expect(dropAt({ x: 100, y: 70 })).toEqual({ side: 'left', at: 0.25 });
    expect(dropAt({ x: 150, y: 50 })).toEqual({ side: 'top', at: 0.25 });
  });

  it('aceita a ponta um pouco para dentro ou para fora da borda', () => {
    expect(dropAt({ x: 100 - BORDER_REACH, y: 90 })).toEqual({
      side: 'left',
      at: 0.5,
    });
    expect(dropAt({ x: 100 + BORDER_REACH, y: 90 })).toEqual({
      side: 'left',
      at: 0.5,
    });
  });

  it('deixa a ponta no ponto de ligação quando ela cai nele', () => {
    expect(dropAt(TOP_HANDLE)).toBeUndefined();
    expect(dropAt({ x: 206, y: 53 })).toBeUndefined();
  });

  it('não escolhe lugar quando o canvas puxou a ponta de longe da borda', () => {
    expect(dropAt({ x: 170, y: 50 - BORDER_REACH - 1 })).toBeUndefined();
  });
});
