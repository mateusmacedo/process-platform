import type { Point } from './blocks';
import {
  boundaryPlace,
  nearestBoundaryPlace,
  newBoundaryPosition,
  settleBoundaries,
} from './boundary-place';
import { block } from './test-graph';

const ACTIVITY = { width: 200, height: 100 };

const owner = {
  ...block({ id: 'work', type: 'task' }),
  position: { x: 500, y: 300 },
};

function boundaryAt(id: string, position: Point) {
  return {
    ...block({ id, type: 'exception' }),
    parentId: 'work',
    position,
  };
}

describe('nearestBoundaryPlace', () => {
  it.each([
    ['embaixo', { x: 90, y: 150 }, { x: 90, y: 84 }, 'bottom'],
    ['em cima', { x: 90, y: -80 }, { x: 90, y: -24 }, 'top'],
    ['à direita', { x: 300, y: 20 }, { x: 184, y: 20 }, 'right'],
    ['à esquerda', { x: -90, y: 20 }, { x: -24, y: 20 }, 'left'],
    ['por dentro', { x: 90, y: 70 }, { x: 90, y: 84 }, 'bottom'],
    ['depois do canto', { x: 400, y: 400 }, { x: 184, y: 84 }, 'bottom'],
  ] as const)('leva o evento à borda: %s', (_name, position, place, side) => {
    expect(nearestBoundaryPlace({ position, activity: ACTIVITY })).toEqual({
      position: place,
      side,
    });
  });
});

describe('boundaryPlace', () => {
  it('mantém embaixo o evento gravado quando a atividade era mais baixa', () => {
    expect(
      boundaryPlace({ position: { x: 160, y: 48 }, activity: ACTIVITY }),
    ).toEqual({ position: { x: 160, y: 84 }, side: 'bottom' });
  });

  it.each([
    ['top', { x: 40, y: -24 }],
    ['right', { x: 184, y: 60 }],
    ['left', { x: -24, y: 60 }],
  ] as const)('mantém o evento do lado %s onde ele está', (side, position) => {
    expect(boundaryPlace({ position, activity: ACTIVITY })).toEqual({
      position,
      side,
    });
  });
});

describe('newBoundaryPosition', () => {
  it('nasce embaixo, da direita para a esquerda, e passa para cima quando a borda enche', () => {
    const attached = [140, 100, 60, 20].map((x, index) =>
      boundaryAt(`b${index}`, { x, y: 48 }),
    );

    expect(newBoundaryPosition({ owner, attached: [] })).toEqual({
      x: 140,
      y: 48,
    });
    expect(
      newBoundaryPosition({ owner, attached: attached.slice(0, 2) }),
    ).toEqual({ x: 60, y: 48 });
    expect(newBoundaryPosition({ owner, attached })).toEqual({
      x: 140,
      y: -24,
    });
  });

  it('ocupa o lugar que ficou livre no meio da fila', () => {
    const attached = [140, 60].map((x) => boundaryAt(`b${x}`, { x, y: 48 }));

    expect(newBoundaryPosition({ owner, attached })).toEqual({ x: 100, y: 48 });
  });

  it('volta ao primeiro lugar quando não sobra nenhum', () => {
    const attached = [-24, 48].flatMap((y) =>
      [140, 100, 60, 20].map((x) => boundaryAt(`b${x}-${y}`, { x, y })),
    );

    expect(newBoundaryPosition({ owner, attached })).toEqual({ x: 140, y: 48 });
  });

  it.each([
    ['na borda de cima', { x: 560, y: 304 }, { x: 40, y: -24 }],
    ['logo fora da direita', { x: 690, y: 330 }, { x: 164, y: 10 }],
  ] as const)('fica onde a pessoa soltou, %s', (_name, droppedAt, position) => {
    expect(newBoundaryPosition({ owner, attached: [], droppedAt })).toEqual(
      position,
    );
  });

  it('vai para o primeiro lugar livre quando a pessoa solta no meio da atividade', () => {
    expect(
      newBoundaryPosition({
        owner,
        attached: [],
        droppedAt: { x: 590, y: 332 },
      }),
    ).toEqual({ x: 140, y: 48 });
  });
});

describe('settleBoundaries', () => {
  const measured = { ...owner, measured: ACTIVITY };
  const moved = boundaryAt('late', { x: 90, y: 200 });

  it('traz de volta à borda só o evento que se moveu', () => {
    const still = boundaryAt('still', { x: 90, y: 200 });

    const [, late, other] = settleBoundaries({
      nodes: [measured, moved, still],
      movedIds: new Set(['work', 'late']),
    });

    expect(late?.position).toEqual({ x: 90, y: 84 });
    expect(other).toBe(still);
  });

  it('deixa solto o evento sem atividade', () => {
    const loose = block({ id: 'loose', type: 'exception' });

    expect(
      settleBoundaries({ nodes: [loose], movedIds: new Set(['loose']) }),
    ).toEqual([loose]);
  });
});
