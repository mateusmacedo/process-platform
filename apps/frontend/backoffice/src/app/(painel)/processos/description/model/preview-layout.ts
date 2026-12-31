import type { GraphNode, Point } from '../../model/blocks';
import { BLOCK_SIZE, GRID_STEP, snapToGrid } from '../../model/geometry';

const ROW_GAP = 4 * GRID_STEP;

/** A próxima linha livre abaixo de tudo o que está no nível, numa coluna; nenhum bloco existente se move. */
export function nextFreePosition(nodes: readonly GraphNode[]): Point {
  if (nodes.length === 0) {
    return { x: 0, y: 0 };
  }
  const left = Math.min(...nodes.map((node) => node.position.x));
  const lowest = Math.max(...nodes.map((node) => node.position.y));
  const free = lowest + BLOCK_SIZE.height + ROW_GAP;
  return { x: snapToGrid(left), y: Math.ceil(free / GRID_STEP) * GRID_STEP };
}
