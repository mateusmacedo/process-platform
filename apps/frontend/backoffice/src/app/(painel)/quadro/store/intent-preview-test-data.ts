import type { Board, BoardCard } from '../model/board';

/** O card com tipo, etiqueta, prazo, responsável, checklist e campos que as prévias mudam. */
export const PREVIEW_CARD: BoardCard = {
  id: 'k-1',
  title: 'Papel',
  typeId: 't-order',
  labelIds: ['l-1'],
  dueDate: '2026-12-10',
  dueDone: true,
  assigneeId: 'p-1',
  checklist: [
    { id: 'i-1', text: 'Cotar', done: false },
    { id: 'i-2', text: 'Comprar', done: false },
  ],
  fields: { valor: 1, nota: 'x' },
};

/** O quadro de Compras com o card das prévias em "A fazer". */
export const PREVIEW_BOARD: Board = {
  lanes: [
    {
      id: 'todo',
      title: 'A fazer',
      cards: [PREVIEW_CARD, { id: 'k-2', title: 'Toner' }],
    },
    { id: 'done', title: 'Concluído', cards: [] },
  ],
  archive: [],
  labels: [],
  nextNumber: 3,
  config: {
    keyPrefix: 'CP',
    cardTypes: [
      { id: 't-order', name: 'Pedido', color: 'info' },
      { id: 't-task', name: 'Tarefa', color: 'primary' },
    ],
  },
};
