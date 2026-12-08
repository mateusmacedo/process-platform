import { boardWithTodo } from './command-store-test-kit';

/** Os membros do espaço do quadro lido. */
export const READINGS_MEMBERS = [
  { personId: 'p-me', name: 'Ana' },
  { personId: 'p-2', name: 'Bia' },
];

/** O quadro de Compras com um card com comentários de quem está e de quem saiu do espaço, e anexos. */
export const READINGS_SEED = boardWithTodo([
  {
    id: 'k-a',
    title: 'Papel',
    comments: [
      { id: 'm-1', authorId: 'p-me', text: 'Meu' },
      { id: 'm-2', authorId: 'p-2', text: 'Dela' },
      { id: 'm-3', authorId: 'p-9', text: 'De quem saiu do espaço' },
    ],
    attachments: [
      { id: 'a-1', name: 'plano.txt' },
      { id: 'a-2', name: 'Site', url: 'https://exemplo.com' },
    ],
  },
  { id: 'k-b', title: 'Toner' },
]);
