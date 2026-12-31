import type { GraphNode } from '../../model/blocks';
import { BLOCK_SIZE, GRID_STEP } from '../../model/geometry';
import { nextFreePosition } from './preview-layout';

function at(id: string, x: number, y: number): GraphNode {
  return { id, type: 'human-task', position: { x, y }, data: { label: id } };
}

describe('nextFreePosition', () => {
  it('sem blocos, dá um ponto alinhado à grade', () => {
    const point = nextFreePosition([]);

    expect(Math.abs(point.x % GRID_STEP)).toBe(0);
    expect(Math.abs(point.y % GRID_STEP)).toBe(0);
  });

  it('fica abaixo do bloco mais baixo, sem sobrepor, e na grade', () => {
    const nodes = [at('a', 0, 320), at('b', 400, 0)];

    const point = nextFreePosition(nodes);

    expect(point.y).toBeGreaterThanOrEqual(320 + BLOCK_SIZE.height);
    expect(Math.abs(point.y % GRID_STEP)).toBe(0);
  });

  it('usa a mesma coluna qualquer que seja o bloco mais baixo', () => {
    const left = nextFreePosition([at('a', 0, 0), at('b', 640, 320)]);
    const right = nextFreePosition([at('a', 640, 0), at('b', 0, 320)]);

    expect(left).toEqual(right);
  });
});
