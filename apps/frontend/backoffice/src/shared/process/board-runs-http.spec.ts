import { failed, succeeded } from '@/shared/api/api-result';

import {
  BOARD_READ_LIMIT,
  type BoardsReadingApi,
  createHttpBoardRunsSource,
  createHttpBoardsSource,
  MAX_PAGES,
  type WorkspaceMembersApi,
} from './board-runs-http';
import type { BoardsSource } from './board-runs-source';
import {
  deliveryRun,
  loadedRuns,
  runBoardNames,
  runningServiceBoard,
  serviceReadingApi,
  serviceRunsSource,
  testServiceBoard,
} from './board-runs-test-kit';
import { FAKE_WORKSPACE_ID, fakeBoardService } from './board-service-fake';
import { type FakeServiceBoard, serviceCard } from './board-service-records';
import { collectTasks, type LoadedBoardTasks } from './board-tasks';

/** Meia hora depois do início das execuções de teste: dentro do prazo de "Separar". */
const IN_TIME = '2026-11-26T10:30:00.000Z';
/** Duas horas depois do início: o prazo de "Separar" já passou. */
const LATE = '2026-11-26T12:00:00.000Z';

const sales = runningServiceBoard({ id: 'board-1', name: 'Vendas' });
const support = runningServiceBoard({
  id: 'board-2',
  name: 'Suporte',
  startedAt: '2026-11-20T09:00:00.000Z',
});

/** Espera a volta seguinte do navegador, para as leituras de quadros se sobreporem. */
function nextTurn(): Promise<void> {
  return new Promise((answer) => setTimeout(answer, 0));
}

function manyBoards(count: number): FakeServiceBoard[] {
  const boards: FakeServiceBoard[] = [];
  for (let number = 1; number <= count; number += 1) {
    boards.push(
      runningServiceBoard({ id: `board-${number}`, name: `Quadro ${number}` }),
    );
  }
  return boards;
}

describe('createHttpBoardRunsSource', () => {
  it('lê os quadros do workspace e as execuções de cada um, das iniciadas há mais tempo para as mais novas', async () => {
    const service = fakeBoardService({ boards: [sales, support] });

    const reading = loadedRuns(
      await serviceRunsSource({ service }).load(IN_TIME),
    );

    expect(service.targetsOf('listBoards')).toEqual([FAKE_WORKSPACE_ID]);
    expect(service.targetsOf('viewBoard')).toEqual(['board-1', 'board-2']);
    expect(runBoardNames(reading)).toEqual(['Suporte', 'Vendas']);
    expect(reading.runs[1]).toMatchObject({
      ref: { boardId: 'board-1', cardId: 'card-1' },
      cardLabel: 'QD-1 Atender',
      cardHref: '/quadro?quadro=board-1&card=QD-1',
    });
    expect(reading.unreadBoards).toEqual([]);
  });

  it('percorre todas as páginas da lista de quadros e dos cards de cada coluna', async () => {
    const cards = [1, 2, 3].map((number) =>
      serviceCard({
        id: `card-${number}`,
        number,
        title: `Pedido ${number}`,
        process: deliveryRun(),
      }),
    );
    const orders = testServiceBoard({ id: 'board-3', name: 'Pedidos', cards });
    const service = fakeBoardService({ boards: [sales, support, orders] });

    const reading = loadedRuns(
      await serviceRunsSource({ service }).load(IN_TIME),
    );

    expect(service.targetsOf('listBoards')).toHaveLength(2);
    expect(reading.runs).toHaveLength(5);
    const ordersPages = service
      .targetsOf('listCards')
      .filter((target) => target === 'board-3/doing');
    expect(ordersPages).toHaveLength(2);
  });

  it('para de pedir páginas no teto, mesmo que o serviço continue paginando', async () => {
    const service = fakeBoardService({
      boards: manyBoards(MAX_PAGES + 1),
      pageSize: 1,
    });

    const reading = loadedRuns(
      await serviceRunsSource({ service }).load(IN_TIME),
    );

    expect(service.targetsOf('listBoards')).toHaveLength(MAX_PAGES);
    expect(reading.runs).toHaveLength(MAX_PAGES);
  });

  it('diz o que está atrasado no instante da leitura', async () => {
    const service = fakeBoardService({ boards: [sales] });
    const source = serviceRunsSource({ service });

    expect(loadedRuns(await source.load(LATE)).runs[0]?.overdue).toBe(true);
    expect(loadedRuns(await source.load(IN_TIME)).runs[0]?.overdue).toBe(false);
  });

  it('usa o nome que o quadro tem agora, e não o da lista', async () => {
    const service = fakeBoardService({ boards: [sales] });
    const renamedSinceList: BoardsReadingApi = {
      ...serviceReadingApi({ service }),
      board: {
        ...service.board,
        listBoards: async (listing) => {
          const answer = await service.board.listBoards(listing);
          service.put({ ...sales, name: 'Vendas diretas' });
          return answer;
        },
      },
    };
    const source = createHttpBoardRunsSource({
      api: renamedSinceList,
      workspaceId: FAKE_WORKSPACE_ID,
    });

    const reading = loadedRuns(await source.load(IN_TIME));

    expect(runBoardNames(reading)).toEqual(['Vendas diretas']);
  });

  it('lê poucos quadros de cada vez e mantém a ordem da lista', async () => {
    const boards = manyBoards(BOARD_READ_LIMIT + 3);
    const service = fakeBoardService({ boards });
    let reading = 0;
    let most = 0;
    const slow: BoardsReadingApi = {
      ...serviceReadingApi({ service }),
      board: {
        ...service.board,
        viewBoard: async (board) => {
          reading += 1;
          most = Math.max(most, reading);
          await nextTurn();
          reading -= 1;
          return service.board.viewBoard(board);
        },
      },
    };
    const source = createHttpBoardRunsSource({
      api: slow,
      workspaceId: FAKE_WORKSPACE_ID,
    });

    const result = loadedRuns(await source.load(IN_TIME));

    expect(most).toBe(BOARD_READ_LIMIT);
    expect(runBoardNames(result)).toEqual(boards.map((item) => item.name));
  });
});

describe('createHttpBoardsSource', () => {
  function tasksSource(
    people: WorkspaceMembersApi,
  ): BoardsSource<LoadedBoardTasks> {
    const service = fakeBoardService({ boards: [sales] });
    return createHttpBoardsSource({
      api: serviceReadingApi({ service, people }),
      workspaceId: FAKE_WORKSPACE_ID,
      collect: collectTasks,
    });
  }

  it('dá às tarefas o nome do responsável pelos membros do espaço', async () => {
    const people: WorkspaceMembersApi = {
      workspace: async (workspaceId) =>
        succeeded({
          members: [{ personId: 'p1', name: `Ana Souza de ${workspaceId}` }],
        }),
    };

    const reading = await tasksSource(people).load(IN_TIME);

    expect(reading).toMatchObject({
      kind: 'loaded',
      tasks: [{ cardLabel: 'QD-1 Atender', assignee: 'Ana Souza de ws-1' }],
    });
  });

  it('segue sem o nome do responsável quando os membros não vêm', async () => {
    const people: WorkspaceMembersApi = {
      workspace: async () => failed({ kind: 'server' }),
    };

    const reading = await tasksSource(people).load(IN_TIME);

    expect(reading).toMatchObject({
      kind: 'loaded',
      tasks: [{ cardLabel: 'QD-1 Atender', assignee: undefined }],
    });
  });
});
