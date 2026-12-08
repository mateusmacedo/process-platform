import { fireEvent, screen, within } from '@testing-library/react';

import type { Board, BoardLane } from './model/board';
import { createBoard } from './model/board-state';

const LANES: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      { id: 'a', title: 'Item A' },
      { id: 'b', title: 'Item B' },
    ],
  },
  {
    id: 'doing',
    title: 'Em andamento',
    cards: [{ id: 'c', title: 'Item C' }],
  },
  { id: 'done', title: 'Concluído', cards: [] },
];

/** O quadro dos testes de coluna: "A fazer" com dois cards, "Em andamento" com um e "Concluído" vazia. */
export function lanesBoard(lanes: readonly BoardLane[] = LANES): Board {
  return createBoard({ lanes });
}

/** As colunas do quadro dos testes de coluna, sem a de id dado. */
export function lanesWithout(laneId: string): readonly BoardLane[] {
  return LANES.filter((lane) => lane.id !== laneId);
}

export function lane(name: string): HTMLElement {
  return screen.getByRole('region', { name });
}

/** Nomes das colunas na ordem da tela; o painel de detalhes também tem um título de nível 2. */
export function laneNames(): string[] {
  return Array.from(
    document.querySelectorAll('[data-lane-title]'),
    (heading) => heading.textContent ?? '',
  );
}

export function cardTitles(laneName: string): string[] {
  return within(lane(laneName))
    .queryAllByRole('heading', { level: 3 })
    .map((heading) => heading.textContent ?? '');
}

export function laneHeading(laneName: string): HTMLElement {
  return within(lane(laneName)).getByRole('heading', { level: 2 });
}

/** O contador da coluna como o leitor de tela o lê, com o limite e o aviso; sem ele, `null`. */
export interface LaneCountParams {
  readonly laneName: string;
  readonly text: string;
}

export function laneCount({
  laneName,
  text,
}: LaneCountParams): HTMLElement | null {
  return within(lane(laneName)).queryByText(
    (_, element) => element?.textContent === text,
  );
}

export interface LaneMenuParams {
  readonly laneName: string;
  readonly item: string;
}

export function openLaneMenu({ laneName, item }: LaneMenuParams): void {
  fireEvent.click(
    screen.getByRole('button', { name: `Ações da coluna ${laneName}` }),
  );
  fireEvent.click(within(lane(laneName)).getByRole('button', { name: item }));
}
