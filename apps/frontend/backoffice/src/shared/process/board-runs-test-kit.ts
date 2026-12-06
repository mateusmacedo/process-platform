import { succeeded } from '@/shared/api/api-result';
import type { CardData } from '@/shared/api/board-contract';
import {
  BOARDS_STORAGE_KEY,
  boardStorageKey,
} from '@/shared/board/storage-keys';

import {
  type BoardsReadingApi,
  createHttpBoardRunsSource,
  type WorkspaceMembersApi,
} from './board-runs-http';
import type {
  BoardRunsReading,
  BoardRunsSource,
  LoadedBoardRuns,
} from './board-runs-source';
import { FAKE_WORKSPACE_ID, type FakeBoardService } from './board-service-fake';
import { type FakeServiceBoard, serviceCard } from './board-service-records';
import { begin, end, planOf, step } from './engine-test-kit';
import type { ProcessPlan } from './plan';
import type { ProcessRun } from './run';

/** Roteiro de teste: Início > Separar > Entregar > Fim. "Separar" tem prazo de 1 hora. */
export const deliveryPlan: ProcessPlan = planOf([
  step({ id: 'start', kind: 'start', to: 'pick' }),
  step({
    id: 'pick',
    to: 'ship',
    data: { label: 'Separar', dueIn: { amount: 1, unit: 'hours' } },
  }),
  step({ id: 'ship', to: 'end', data: { label: 'Entregar' } }),
  end({ id: 'end' }),
]);

/**
 * Execução do roteiro de entrega, parada em "Separar" desde `STARTED_AT` do motor de teste; `overrides` troca só o que
 * o teste precisa.
 */
export function deliveryRun(overrides: Partial<ProcessRun> = {}): ProcessRun {
  return { ...begin(deliveryPlan), ...overrides };
}

/** O roteiro como o quadro o guarda, na versão das execuções de teste. */
export function storedPlan(plan: ProcessPlan): Record<string, unknown> {
  return { definitionId: 'process-1', version: 1, name: 'Processo', plan };
}

export interface TestBoardParams {
  /** Cards da coluna, como gravados; podem vir fora do formato, para testar a leitura tolerante. */
  readonly cards: readonly unknown[];
  /** Roteiros guardados no quadro; sem valor, o de entrega. */
  readonly processes?: unknown;
}

/** Conteúdo de um quadro como o painel grava, com os cards numa coluna só. */
export function testBoard(params: TestBoardParams): Record<string, unknown> {
  const { cards, processes = [storedPlan(deliveryPlan)] } = params;
  return {
    lanes: [{ id: 'doing', title: 'Fazendo', cards }],
    archive: [],
    labels: [],
    nextNumber: 100,
    config: { keyPrefix: 'QD' },
    processes,
  };
}

export interface TestServiceBoardParams {
  readonly id: string;
  readonly name: string;
  /** Cards da coluna, como o serviço `board` os devolve. */
  readonly cards: readonly CardData[];
  /** Roteiros guardados no campo de transição do quadro; sem valor, o de entrega. */
  readonly processes?: readonly unknown[];
}

/** Quadro do serviço `board` com os cards numa coluna só e os roteiros no campo de transição, como o quadro grava. */
export function testServiceBoard(
  params: TestServiceBoardParams,
): FakeServiceBoard {
  const { id, name, cards, processes = [storedPlan(deliveryPlan)] } = params;
  return {
    id,
    name,
    legacyBindings: { startBindings: [], processes },
    columns: [{ id: 'doing', cards }],
  };
}

export interface RunningServiceBoardParams {
  readonly id: string;
  readonly name: string;
  /** Quando a execução do card começou; sem valor, o início do motor de teste. */
  readonly startedAt?: string;
}

/** Quadro do serviço com um card em andamento, o `QD-1 Atender`, da pessoa `p1`. */
export function runningServiceBoard(
  params: RunningServiceBoardParams,
): FakeServiceBoard {
  const { id, name, startedAt } = params;
  const overrides = startedAt === undefined ? {} : { startedAt };
  const card = serviceCard({
    id: 'card-1',
    number: 1,
    title: 'Atender',
    assigneeId: 'p1',
    process: deliveryRun(overrides),
  });
  return testServiceBoard({ id, name, cards: [card] });
}

const NO_MEMBERS: WorkspaceMembersApi = {
  workspace: async () => succeeded({ members: [] }),
};

export interface ServiceReadingParams {
  readonly service: FakeBoardService;
  /** Os membros do espaço; sem eles, um espaço sem membros. */
  readonly people?: WorkspaceMembersApi;
  /** Workspace ativo; sem ele, o do serviço simulado. */
  readonly workspaceId?: string;
}

/** O que a leitura dos quadros usa, sobre o serviço simulado. */
export function serviceReadingApi(
  params: ServiceReadingParams,
): BoardsReadingApi {
  const { service, people = NO_MEMBERS } = params;
  return { board: service.board, cards: service.cards, people };
}

/** As execuções lidas do serviço simulado, no workspace dele, salvo outro pedido. */
export function serviceRunsSource(
  params: ServiceReadingParams,
): BoardRunsSource {
  const { workspaceId = FAKE_WORKSPACE_ID } = params;
  return createHttpBoardRunsSource({
    api: serviceReadingApi(params),
    workspaceId,
  });
}

/** A leitura que achou as execuções; o teste falha se ela falhou. */
export function loadedRuns(reading: BoardRunsReading): LoadedBoardRuns {
  expect(reading).toMatchObject({ kind: 'loaded' });
  return reading as LoadedBoardRuns;
}

/** O quadro de cada execução, na ordem da lista. */
export function runBoardNames(reading: LoadedBoardRuns): readonly string[] {
  return reading.runs.map((run) => run.boardName);
}

export interface TestBoardDocument {
  readonly id: string;
  readonly name: string;
  readonly board: unknown;
}

/** Grava no navegador a lista de quadros e o conteúdo de cada um, como o quadro faz; sem `board`, só entra na lista. */
export function storeBoards(boards: readonly TestBoardDocument[]): void {
  const list: Pick<TestBoardDocument, 'id' | 'name'>[] = [];
  for (const { id, name, board } of boards) {
    list.push({ id, name });
    if (board !== undefined) {
      window.localStorage.setItem(
        boardStorageKey(id),
        JSON.stringify({ version: 3, board }),
      );
    }
  }
  window.localStorage.setItem(
    BOARDS_STORAGE_KEY,
    JSON.stringify({ version: 1, boards: list }),
  );
}
