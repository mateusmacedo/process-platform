import type { Board } from '../model/board';
import { type BoardHolder, createBoardReads } from './board-reads';
import {
  type BoardSeed,
  createFakeBoardService,
} from './board-service-test-kit';
import {
  BOARD_SEED,
  cardOnScreen,
  idsIn,
  laneOf,
  methods,
  WORKSPACE_ID,
} from './command-store-test-kit';
import type { BoardScope } from './intent-acceptance';
import {
  boardRevisionKey,
  cardRevisionKey,
  cardTypeRevisionKey,
  columnRevisionKey,
  createRevisionBook,
} from './revision-book';

function setup(seed: BoardSeed = BOARD_SEED) {
  const service = createFakeBoardService();
  service.seed(seed);
  const revisions = createRevisionBook();
  const scope: BoardScope = {
    api: service,
    workspaceId: WORKSPACE_ID,
    boardId: seed.id,
    revisions,
  };
  let board: Board | null = null;
  const holder: BoardHolder = {
    current: () => board,
    replace: (next) => {
      board = next;
    },
    update: (change) => {
      if (board !== null) {
        board = change(board);
      }
    },
  };
  const reads = createBoardReads({ scope, holder });
  return { service, revisions, reads, board: () => board };
}

const SIX_COLUMNS: BoardSeed = {
  id: 'b-6',
  name: 'Seis colunas',
  columns: ['c1', 'c2', 'c3', 'c4', 'c5', 'c6'].map((id) => ({
    id,
    name: id,
    cards: [{ id: `k-${id}`, title: `Card ${id}` }],
  })),
};

describe('createBoardReads: readBoard', () => {
  it('lê o quadro e a primeira página de cada coluna, e anota as revisões', async () => {
    const { reads, revisions, board } = setup();

    const failure = await reads.readBoard();

    expect(failure).toBeNull();
    expect(idsIn({ board: board(), laneId: 'todo' })).toEqual([
      'k-a',
      'k-b',
      'k-c',
    ]);
    expect(laneOf({ board: board(), laneId: 'doing' })?.page).toEqual({
      kind: 'ready',
      hasMore: false,
    });
    expect(revisions.of(boardRevisionKey('b-1'))).toBe(1);
    expect(revisions.of(columnRevisionKey('todo'))).toBe(1);
    expect(revisions.of(cardTypeRevisionKey('t-order'))).toBe(1);
    expect(revisions.of(cardRevisionKey('k-a'))).toBe(1);
  });

  it('devolve a falha da leitura do quadro e deixa a tela sem quadro', async () => {
    const { service, reads, board } = setup();
    service.failNext({ method: 'viewBoard', failure: { kind: 'network' } });

    const failure = await reads.readBoard();

    expect(failure).toMatchObject({ kind: 'network' });
    expect(board()).toBeNull();
  });

  it('lê as colunas 4 de cada vez', async () => {
    const { service, reads, board } = setup(SIX_COLUMNS);
    const original = service.cards.listCards;
    let running = 0;
    let peak = 0;
    vi.spyOn(service.cards, 'listCards').mockImplementation(async (listing) => {
      running += 1;
      peak = Math.max(peak, running);
      const result = await original(listing);
      running -= 1;
      return result;
    });

    await reads.readBoard();

    expect(peak).toBe(4);
    expect(board()?.lanes.map((lane) => lane.page?.kind)).toEqual(
      Array(6).fill('ready'),
    );
  });

  it('mostra na coluna a falha da leitura dela e lê as outras', async () => {
    const { service, reads, board } = setup();
    service.failNext({ method: 'listCards', failure: { kind: 'network' } });

    await reads.readBoard();

    expect(laneOf({ board: board(), laneId: 'todo' })?.page).toEqual({
      kind: 'failed',
      message: expect.stringContaining('servidor'),
    });
    expect(laneOf({ board: board(), laneId: 'doing' })?.page?.kind).toBe(
      'ready',
    );
  });
});

describe('createBoardReads: readLayout', () => {
  it('relê as colunas e os catálogos, mantém os cards lidos e anota a revisão nova do tipo', async () => {
    const { service, reads, revisions, board } = setup();
    await reads.readBoard();
    await service.board.changeCardType({
      workspaceId: WORKSPACE_ID,
      boardId: 'b-1',
      idempotencyKey: 'por-fora',
      typeId: 't-task',
      name: 'Atividade',
      revision: 1,
    });
    await service.board.addColumn({
      workspaceId: WORKSPACE_ID,
      boardId: 'b-1',
      idempotencyKey: 'por-fora-2',
      name: 'Revisão',
    });

    const details = await reads.readLayout();

    expect(details?.cardTypes.find((type) => type.id === 't-task')?.name).toBe(
      'Atividade',
    );
    expect(revisions.of(cardTypeRevisionKey('t-task'))).toBe(2);
    expect(idsIn({ board: board(), laneId: 'todo' })).toEqual([
      'k-a',
      'k-b',
      'k-c',
    ]);
    expect(board()?.lanes.map((lane) => lane.title)).toEqual([
      'A fazer',
      'Em andamento',
      'Concluído',
      'Revisão',
    ]);
    const added = board()?.lanes.find((lane) => lane.title === 'Revisão');
    expect(added?.page).toEqual({ kind: 'ready', hasMore: false });
  });

  it('devolve nulo e não muda a tela quando a leitura falha', async () => {
    const { service, reads, board } = setup();
    await reads.readBoard();
    const before = board();
    service.failNext({ method: 'viewBoard', failure: { kind: 'timeout' } });

    const details = await reads.readLayout();

    expect(details).toBeNull();
    expect(board()).toBe(before);
  });
});

describe('createBoardReads: readKnownCard', () => {
  it('relê o card que está na tela e anota a revisão nova', async () => {
    const { service, reads, revisions, board } = setup();
    await reads.readBoard();
    service.editElsewhere({ cardId: 'k-a', title: 'Papel reciclado' });

    await reads.readKnownCard('k-a');

    expect(cardOnScreen({ board: board(), cardId: 'k-a' })?.title).toBe(
      'Papel reciclado',
    );
    expect(revisions.of(cardRevisionKey('k-a'))).toBe(2);
  });

  it('não põe na tela o card que ela ainda não leu', async () => {
    const { service, reads, board } = setup();
    service.setPageSize(2);
    await reads.readBoard();
    const before = board();

    await reads.readKnownCard('k-c');

    expect(cardOnScreen({ board: board(), cardId: 'k-c' })).toBeUndefined();
    expect(board()).toBe(before);
  });

  it('mantém a tela quando a leitura do card falha', async () => {
    const { service, reads, board } = setup();
    await reads.readBoard();
    const before = board();
    service.failNext({ method: 'viewCard', failure: { kind: 'network' } });

    await reads.readKnownCard('k-a');

    expect(board()).toBe(before);
  });
});

describe('createBoardReads: loadMore', () => {
  it('lê a página seguinte da coluna e soma aos cards que ela mostra', async () => {
    const { service, reads, board } = setup();
    service.setPageSize(2);
    await reads.readBoard();

    await reads.loadMore('todo');

    expect(idsIn({ board: board(), laneId: 'todo' })).toEqual([
      'k-a',
      'k-b',
      'k-c',
    ]);
    expect(laneOf({ board: board(), laneId: 'todo' })?.page).toEqual({
      kind: 'ready',
      hasMore: false,
    });
  });

  it('não lê nada da coluna que não existe nem da que já está inteira', async () => {
    const { service, reads } = setup();
    await reads.readBoard();
    const before = service.calls.length;

    await reads.loadMore('nenhuma');
    await reads.loadMore('todo');

    expect(service.calls).toHaveLength(before);
  });

  it('relê a primeira página da coluna que falhou', async () => {
    const { service, reads, board } = setup();
    service.failNext({ method: 'listCards', failure: { kind: 'network' } });
    await reads.readBoard();
    const before = service.calls.length;

    await reads.loadMore('todo');

    expect(methods(service).slice(before)).toEqual(['listCards']);
    expect(idsIn({ board: board(), laneId: 'todo' })).toEqual([
      'k-a',
      'k-b',
      'k-c',
    ]);
    expect(laneOf({ board: board(), laneId: 'todo' })?.page?.kind).toBe(
      'ready',
    );
  });
});

describe('createBoardReads: rereadColumns', () => {
  it('troca os cards das colunas pelos da primeira página lida de novo', async () => {
    const { service, reads, board } = setup();
    await reads.readBoard();
    await service.cards.moveCard({
      workspaceId: WORKSPACE_ID,
      cardId: 'k-a',
      columnId: 'doing',
      idempotencyKey: 'por-fora',
    });

    await reads.rereadColumns(['doing', 'todo']);

    expect(idsIn({ board: board(), laneId: 'todo' })).toEqual(['k-b', 'k-c']);
    expect(idsIn({ board: board(), laneId: 'doing' })).toEqual(['k-d', 'k-a']);
    expect(laneOf({ board: board(), laneId: 'todo' })?.page).toEqual({
      kind: 'ready',
      hasMore: false,
    });
  });
});
