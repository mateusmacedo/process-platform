import { API_ERROR_MESSAGES } from '@/shared/api/api-result';

import {
  loadedRuns,
  runBoardNames,
  runningServiceBoard,
  serviceRunsSource,
} from './board-runs-test-kit';
import { fakeBoardService } from './board-service-fake';
import type { FakeServiceBoard } from './board-service-records';

/** Meia hora depois do início das execuções de teste: dentro do prazo de "Separar". */
const IN_TIME = '2026-11-26T10:30:00.000Z';

const sales = runningServiceBoard({ id: 'board-1', name: 'Vendas' });
const support = runningServiceBoard({ id: 'board-2', name: 'Suporte' });

describe('createHttpBoardRunsSource quando o serviço falha', () => {
  it('não acha os quadros de outro workspace', async () => {
    const service = fakeBoardService({ boards: [sales] });

    const reading = await serviceRunsSource({
      service,
      workspaceId: 'ws-2',
    }).load(IN_TIME);

    expect(service.targetsOf('listBoards')).toEqual(['ws-2']);
    expect(reading).toEqual({
      kind: 'failed',
      message: API_ERROR_MESSAGES['not-found'],
    });
  });

  it('falha inteira, com o motivo, quando a lista de quadros não vem', async () => {
    const service = fakeBoardService({ boards: [sales] });
    service.failNext({ operation: 'listBoards', kind: 'network' });

    const reading = await serviceRunsSource({ service }).load(IN_TIME);

    expect(reading).toEqual({
      kind: 'failed',
      message: API_ERROR_MESSAGES.network,
    });
    expect(service.targetsOf('viewBoard')).toEqual([]);
  });

  it('segue com os outros quando um quadro falha, e diz o nome do que faltou', async () => {
    const service = fakeBoardService({ boards: [sales, support] });
    service.failNext({ operation: 'viewBoard', kind: 'server' });

    const reading = loadedRuns(
      await serviceRunsSource({ service }).load(IN_TIME),
    );

    expect(runBoardNames(reading)).toEqual(['Suporte']);
    expect(reading.unreadBoards).toEqual(['Vendas']);
  });

  it('conta como falha do quadro os cards de uma coluna que não vêm', async () => {
    const service = fakeBoardService({ boards: [sales, support] });
    service.failNext({ operation: 'listCards', kind: 'server' });

    const reading = loadedRuns(
      await serviceRunsSource({ service }).load(IN_TIME),
    );

    expect(runBoardNames(reading)).toEqual(['Suporte']);
    expect(reading.unreadBoards).toEqual(['Vendas']);
  });

  it('não conta como falha o quadro que saiu do servidor depois da lista', async () => {
    const service = fakeBoardService({ boards: [sales, support] });
    service.failNext({ operation: 'viewBoard', kind: 'not-found' });

    const reading = loadedRuns(
      await serviceRunsSource({ service }).load(IN_TIME),
    );

    expect(runBoardNames(reading)).toEqual(['Suporte']);
    expect(reading.unreadBoards).toEqual([]);
  });

  it('deixa de fora só a coluna que saiu do quadro depois de ele ser lido', async () => {
    const twoColumns: FakeServiceBoard = {
      ...sales,
      columns: [{ id: 'todo', cards: [] }, ...sales.columns],
    };
    const service = fakeBoardService({ boards: [twoColumns] });
    service.failNext({ operation: 'listCards', kind: 'not-found' });

    const reading = loadedRuns(
      await serviceRunsSource({ service }).load(IN_TIME),
    );

    expect(runBoardNames(reading)).toEqual(['Vendas']);
    expect(reading.unreadBoards).toEqual([]);
  });

  it('falha inteira, com o motivo do primeiro, quando nenhum quadro pôde ser lido', async () => {
    const service = fakeBoardService({ boards: [sales, support] });
    service.failNext({ operation: 'viewBoard', kind: 'timeout' });
    service.failNext({ operation: 'viewBoard', kind: 'server' });

    expect(await serviceRunsSource({ service }).load(IN_TIME)).toEqual({
      kind: 'failed',
      message: API_ERROR_MESSAGES.timeout,
    });
  });

  it('não é falha a lista sem quadro nenhum, nem a que só tem quadro que já saiu do servidor', async () => {
    const gone = fakeBoardService({ boards: [sales] });
    gone.failNext({ operation: 'viewBoard', kind: 'not-found' });
    const empty = { kind: 'loaded', runs: [], unreadBoards: [] };

    expect(
      await serviceRunsSource({ service: fakeBoardService() }).load(IN_TIME),
    ).toEqual(empty);
    expect(await serviceRunsSource({ service: gone }).load(IN_TIME)).toEqual(
      empty,
    );
  });
});
