import {
  type ApiErrorKind,
  type ApiFailure,
  type ApiResult,
  failed,
  succeeded,
} from '@/shared/api/api-result';
import type { BoardApi } from '@/shared/api/board-api';
import type { CardData } from '@/shared/api/board-contract';
import type { CardApi } from '@/shared/api/card-api';

import {
  cardsOf,
  detailsOf,
  type FakeServiceBoard,
  pageOf,
  placed,
  summaryOf,
} from './board-service-records';

/** O workspace em que o serviço simulado guarda os quadros; outro workspace não acha nada. */
export const FAKE_WORKSPACE_ID = 'ws-1';

const DEFAULT_PAGE_SIZE = 2;

export type FakeServiceOperation =
  | 'listBoards'
  | 'viewBoard'
  | 'listCards'
  | 'viewCard';

/** Uma chamada que o serviço simulado recebeu, com o alvo: o workspace, o quadro, `quadro/coluna` ou o card. */
export interface FakeServiceCall {
  readonly operation: FakeServiceOperation;
  readonly target: string;
}

export interface FakeServiceFailure {
  readonly operation: FakeServiceOperation;
  readonly kind: ApiErrorKind;
}

/** As rotas de leitura do serviço `board` em memória, paginadas, para os testes de quem lê os quadros. */
export interface FakeBoardService {
  readonly board: Pick<BoardApi, 'listBoards' | 'viewBoard'>;
  readonly cards: Pick<CardApi, 'listCards' | 'viewCard'>;
  readonly calls: readonly FakeServiceCall[];
  /** Os alvos das chamadas da operação, na ordem em que chegaram. */
  readonly targetsOf: (operation: FakeServiceOperation) => readonly string[];
  /** Troca ou acrescenta o quadro, como outro cliente faria. */
  readonly put: (board: FakeServiceBoard) => void;
  /** A próxima chamada da operação falha com o caso de erro. */
  readonly failNext: (failure: FakeServiceFailure) => void;
}

export interface FakeBoardServiceParams {
  readonly boards?: readonly FakeServiceBoard[];
  /** Itens por página das listas; sem ele, 2, para a leitura passar por mais de uma página. */
  readonly pageSize?: number;
}

function notFound(): ApiFailure {
  return failed({ kind: 'not-found', status: 404 });
}

interface AnswerParams<T> {
  readonly call: FakeServiceCall;
  readonly workspaceId: string;
  /** O que o serviço responde quando nada foi combinado para a chamada. */
  readonly apply: () => ApiResult<T>;
}

/** O que as rotas simuladas dividem: os quadros guardados, o tamanho da página e a resposta combinada. */
interface FakeServiceState {
  readonly boards: ReadonlyMap<string, FakeServiceBoard>;
  readonly pageSize: number;
  readonly answer: <T>(answering: AnswerParams<T>) => Promise<ApiResult<T>>;
}

interface FindCardParams {
  readonly boards: ReadonlyMap<string, FakeServiceBoard>;
  readonly cardId: string;
}

/** O card nas colunas ou entre os arquivados de algum quadro. */
function findCard(params: FindCardParams): CardData | undefined {
  const { boards, cardId } = params;
  for (const board of boards.values()) {
    const card = cardsOf(board).find((item) => item.id === cardId);
    if (card !== undefined) {
      return card;
    }
  }
  return undefined;
}

function boardRoutes(state: FakeServiceState): FakeBoardService['board'] {
  const { boards, pageSize, answer } = state;
  return {
    listBoards: ({ workspaceId, cursor }) =>
      answer({
        call: { operation: 'listBoards', target: workspaceId },
        workspaceId,
        apply: () => {
          const items = [...boards.values()].map(summaryOf);
          return succeeded(pageOf({ items, cursor, size: pageSize }));
        },
      }),
    viewBoard: ({ workspaceId, boardId }) =>
      answer({
        call: { operation: 'viewBoard', target: boardId },
        workspaceId,
        apply: () => {
          const board = boards.get(boardId);
          return board === undefined ? notFound() : succeeded(detailsOf(board));
        },
      }),
  };
}

function cardRoutes(state: FakeServiceState): FakeBoardService['cards'] {
  const { boards, pageSize, answer } = state;
  return {
    listCards: ({ workspaceId, boardId, columnId, cursor }) =>
      answer({
        call: { operation: 'listCards', target: `${boardId}/${columnId}` },
        workspaceId,
        apply: () => {
          const column = boards
            .get(boardId)
            ?.columns.find((item) => item.id === columnId);
          if (column === undefined) {
            return notFound();
          }
          const items = column.cards;
          return succeeded(pageOf({ items, cursor, size: pageSize }));
        },
      }),
    viewCard: ({ workspaceId, cardId }) =>
      answer({
        call: { operation: 'viewCard', target: cardId },
        workspaceId,
        apply: () => {
          const card = findCard({ boards, cardId });
          return card === undefined ? notFound() : succeeded(card);
        },
      }),
  };
}

export function fakeBoardService(
  params: FakeBoardServiceParams = {},
): FakeBoardService {
  const { pageSize = DEFAULT_PAGE_SIZE } = params;
  const boards = new Map<string, FakeServiceBoard>();
  const calls: FakeServiceCall[] = [];
  const failures: FakeServiceFailure[] = [];

  const put = (board: FakeServiceBoard): void => {
    boards.set(board.id, placed(board));
  };
  const takeFailure = (
    operation: FakeServiceOperation,
  ): ApiErrorKind | undefined => {
    const index = failures.findIndex((item) => item.operation === operation);
    if (index < 0) {
      return undefined;
    }
    const [failure] = failures.splice(index, 1);
    return failure.kind;
  };
  const answer = <T>(answering: AnswerParams<T>): Promise<ApiResult<T>> => {
    const { call, workspaceId, apply } = answering;
    calls.push(call);
    const failure = takeFailure(call.operation);
    if (failure !== undefined) {
      return Promise.resolve(failed({ kind: failure }));
    }
    const result = workspaceId === FAKE_WORKSPACE_ID ? apply() : notFound();
    return Promise.resolve(result);
  };

  for (const board of params.boards ?? []) {
    put(board);
  }

  const state: FakeServiceState = { boards, pageSize, answer };
  return {
    calls,
    targetsOf: (operation) => {
      const targets: string[] = [];
      for (const call of calls) {
        if (call.operation === operation) {
          targets.push(call.target);
        }
      }
      return targets;
    },
    put,
    failNext: (failure) => {
      failures.push(failure);
    },
    board: boardRoutes(state),
    cards: cardRoutes(state),
  };
}
