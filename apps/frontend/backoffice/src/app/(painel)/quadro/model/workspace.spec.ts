import {
  boardStorageKey,
  neighborBoard,
  validBoardName,
  type WorkspaceBoard,
} from './workspace';

const boards: readonly WorkspaceBoard[] = [
  { id: 'board-1', name: 'Principal' },
  { id: 'board-2', name: 'Operações' },
  { id: 'board-3', name: 'Jurídico' },
];

function without(boardId: string): readonly WorkspaceBoard[] {
  return boards.filter((board) => board.id !== boardId);
}

describe('lista de quadros', () => {
  it('guarda as preferências de tela de cada quadro numa chave própria', () => {
    expect(boardStorageKey('board-1')).toBe('backoffice:quadro:board-1:v1');
    expect(boardStorageKey('b-9')).toBe('backoffice:quadro:b-9:v1');
  });

  it('valida o nome sem repetir o de outro quadro', () => {
    expect(validBoardName({ boards, name: '  Novo  ' })).toBe('Novo');
    expect(validBoardName({ boards, name: '   ' })).toBeNull();
    expect(validBoardName({ boards, name: 'operacoes' })).toBeNull();
    expect(
      validBoardName({ boards, name: 'Operações', boardId: 'board-2' }),
    ).toBe('Operações');
  });

  it('abre o vizinho da esquerda quando o quadro aberto some', () => {
    const after = without('board-2');
    expect(neighborBoard({ before: boards, after, boardId: 'board-2' })).toBe(
      'board-1',
    );
    expect(neighborBoard({ before: boards, after, boardId: 'board-3' })).toBe(
      'board-3',
    );
    expect(
      neighborBoard({
        before: boards,
        after: without('board-1'),
        boardId: 'board-1',
      }),
    ).toBe('board-2');
  });
});
