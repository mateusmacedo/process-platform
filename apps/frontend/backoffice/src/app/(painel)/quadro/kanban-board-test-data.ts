import type { BoardLane } from './model/board';

/** Três colunas: "A fazer" com dois cards, "Em andamento" com um e "Concluído" vazia. */
export const KANBAN_LANES: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      { id: 'a', title: 'Item A', description: 'Descrição do A' },
      { id: 'b', title: 'Item B' },
    ],
  },
  { id: 'doing', title: 'Em andamento', cards: [{ id: 'c', title: 'Item C' }] },
  { id: 'done', title: 'Concluído', cards: [] },
];
