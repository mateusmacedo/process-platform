import { createBoard } from './board-state';
import { boardProgress, cardLookups } from './card-lookups';

const board = createBoard({
  lanes: [
    {
      id: 'todo',
      title: 'A fazer',
      cards: [
        { id: 'p', title: 'Pai', children: { total: 3, done: 2 } },
        { id: 'f', title: 'Filho', parentId: 'q' },
        { id: 'q', title: 'Outro pai', children: { total: 0, done: 0 } },
        { id: 'r', title: 'Pai do documento' },
        { id: 'g', title: 'Neto', parentId: 'r' },
      ],
    },
    { id: 'done', title: 'Concluído', cards: [] },
  ],
  config: { keyPrefix: 'QD', doneLaneId: 'done' },
});

describe('boardProgress', () => {
  it('usa a contagem do serviço e, sem ela, a das colunas na tela', () => {
    const progress = boardProgress(board);

    expect(progress.get('p')).toEqual({ done: 2, total: 3 });
    expect(progress.has('q')).toBe(false);
    expect(progress.get('r')).toEqual({ done: 0, total: 1 });
  });

  it('não mostra progresso sem coluna de conclusão, nem o contado pelo serviço', () => {
    const withoutDone = { ...board, config: { keyPrefix: 'QD' } };

    expect(boardProgress(withoutDone).has('p')).toBe(false);
  });
});

describe('cardLookups', () => {
  it('leva o progresso do quadro para as visões', () => {
    const lookups = cardLookups({ board, shown: board.lanes, people: [] });

    expect(lookups.progress.get('p')).toEqual({ done: 2, total: 3 });
    expect(lookups.titles.get('g')).toBe('Neto');
  });

  it('dá o nome de cada pessoa recebida, e não o das pessoas guardadas no quadro', () => {
    const withStoredPeople = {
      ...board,
      config: {
        ...board.config,
        people: [{ id: 'person-1', name: 'Nome guardado' }],
      },
    };

    const lookups = cardLookups({
      board: withStoredPeople,
      shown: board.lanes,
      people: [{ id: 'person-2', name: 'Bia Souza' }],
    });

    expect(lookups.people.get('person-2')).toBe('Bia Souza');
    expect(lookups.people.has('person-1')).toBe(false);
  });
});
