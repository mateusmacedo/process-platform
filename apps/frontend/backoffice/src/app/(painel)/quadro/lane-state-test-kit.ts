import { fireEvent, screen, within } from '@testing-library/react';

import { lane } from './lane-screen-test-kit';
import type { Board, BoardLane } from './model/board';
import { createBoard } from './model/board-state';

const LANES: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      { id: 'a', title: 'Item A', description: 'Descrição do A' },
      { id: 'b', title: 'Item B', parentId: 'a' },
    ],
  },
  { id: 'doing', title: 'Em andamento', cards: [{ id: 'c', title: 'Item C' }] },
  { id: 'done', title: 'Concluído', cards: [] },
];

/**
 * O quadro dos testes de estado das colunas: "A fazer" com o Item A e o filho Item B, "Em andamento" com o Item C e
 * "Concluído" vazia.
 */
export function laneStateBoard(): Board {
  return createBoard({ lanes: LANES });
}

export interface LaneMenuItemParams {
  readonly laneName: string;
  readonly item: string;
}

/** Abre o menu de ações da coluna e devolve o item pedido, sem acioná-lo. */
export function menuItem(params: LaneMenuItemParams): HTMLButtonElement {
  fireEvent.click(
    screen.getByRole('button', { name: `Ações da coluna ${params.laneName}` }),
  );
  return within(lane(params.laneName)).getByRole('button', {
    name: params.item,
  }) as HTMLButtonElement;
}
