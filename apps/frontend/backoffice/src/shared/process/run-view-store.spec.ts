import { parseRunViewRef, runViewRef } from './run-view-store';

describe('runViewRef', () => {
  it('junta o id do quadro e o id do card', () => {
    expect(runViewRef({ boardId: 'board-1', cardId: 'card-7' })).toBe(
      'board-1:card-7',
    );
  });
});

describe('parseRunViewRef', () => {
  it('separa o id do quadro e o id do card', () => {
    expect(parseRunViewRef('board-1:card-7')).toEqual({
      boardId: 'board-1',
      cardId: 'card-7',
    });
  });

  it('é o inverso da referência que o quadro monta', () => {
    const ref = runViewRef({ boardId: 'board-2', cardId: 'card:com:pontos' });

    expect(parseRunViewRef(ref)).toEqual({
      boardId: 'board-2',
      cardId: 'card:com:pontos',
    });
  });

  it.each([
    ['sem referência', null],
    ['vazia', ''],
    ['sem o separador', 'board-1'],
    ['sem o quadro', ':card-1'],
    ['sem o card', 'board-1:'],
  ])('não lê a referência %s', (_case, ref) => {
    expect(parseRunViewRef(ref)).toBeNull();
  });
});
