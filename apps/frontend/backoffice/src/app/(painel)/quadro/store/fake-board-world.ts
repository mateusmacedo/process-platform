import {
  type ApiErrorKind,
  type ApiResult,
  failed,
} from '@/shared/api/api-result';
import type { ActivityEntryData } from '@/shared/api/card-extras-contract';

import {
  type FakeBoard,
  type FoundCard,
  type FoundColumn,
  refusal,
} from './fake-board-records';

/** O que o serviço simulado recebeu: a rota (pelo nome do método), a chave da intenção e a revisão do `If-Match`. */
export interface ReceivedCall {
  readonly method: string;
  readonly idempotencyKey?: string;
  readonly revision?: number;
}

export interface SimulatedFailure {
  readonly kind: ApiErrorKind;
  readonly status?: number;
  readonly code?: string;
}

export interface FakePerson {
  readonly personId: string;
  readonly name: string;
}

/** O estado compartilhado pelas rotas simuladas e o que todas elas fazem: registrar a chamada, falhar e repetir o recibo. */
export interface FakeWorld {
  readonly boards: Map<string, FakeBoard>;
  readonly calls: ReceivedCall[];
  readonly members: FakePerson[];
  /** O histórico de cada card, do registro mais recente ao mais antigo, como o teste semeou. */
  readonly activity: Map<string, ActivityEntryData[]>;
  /** Itens por página nas leituras paginadas. */
  readonly settings: { pageSize: number };
  /** O próximo número da sequência, que dá o id e o número de cada coisa criada. */
  readonly sequence: () => number;
  readonly nextId: (prefix: string) => string;
  /** O instante de cada registro, que avança um segundo a cada chamada. */
  readonly now: () => string;
  readonly failNext: (method: string, failure: SimulatedFailure) => void;
  readonly handle: <T>(
    call: ReceivedCall,
    run: () => ApiResult<T>,
  ) => Promise<ApiResult<T>>;
  readonly findColumn: (columnId: string) => FoundColumn | undefined;
  readonly findCard: (cardId: string) => FoundCard | undefined;
  readonly onBoard: <T>(
    boardId: string,
    run: (board: FakeBoard) => ApiResult<T>,
  ) => ApiResult<T>;
  readonly onColumn: <T>(
    columnId: string,
    run: (found: FoundColumn) => ApiResult<T>,
  ) => ApiResult<T>;
  readonly onCard: <T>(
    cardId: string,
    run: (found: FoundCard) => ApiResult<T>,
  ) => ApiResult<T>;
}

interface Receipt {
  readonly method: string;
  readonly result: ApiResult<unknown>;
}

const FIRST_INSTANT = Date.UTC(2026, 11, 1, 12, 0, 0);
const ONE_SECOND = 1000;

export function createFakeWorld(): FakeWorld {
  const boards = new Map<string, FakeBoard>();
  const calls: ReceivedCall[] = [];
  const failures = new Map<string, SimulatedFailure>();
  const receipts = new Map<string, Receipt>();
  let counter = 0;
  let ticks = 0;

  function sequence(): number {
    counter += 1;
    return counter;
  }

  function findColumn(columnId: string): FoundColumn | undefined {
    for (const board of boards.values()) {
      const column = board.columns.find((item) => item.id === columnId);
      if (column) {
        return { board, column };
      }
    }
    return undefined;
  }

  function findCard(cardId: string): FoundCard | undefined {
    for (const board of boards.values()) {
      for (const column of board.columns) {
        const card = column.cards.find((item) => item.id === cardId);
        if (card) {
          return { board, column, card };
        }
      }
    }
    return undefined;
  }

  function simulatedFailure<T>(failure: SimulatedFailure): ApiResult<T> {
    if (failure.code === undefined) {
      return failed({ kind: failure.kind, status: failure.status });
    }
    return refusal(failure.status ?? 500, failure.code);
  }

  return {
    boards,
    calls,
    members: [],
    activity: new Map(),
    settings: { pageSize: 20 },
    sequence,
    nextId: (prefix) => `${prefix}-${sequence()}`,
    now() {
      ticks += 1;
      return new Date(FIRST_INSTANT + ticks * ONE_SECOND).toISOString();
    },
    failNext: (method, failure) => {
      failures.set(method, failure);
    },
    async handle(call, run) {
      calls.push({
        method: call.method,
        idempotencyKey: call.idempotencyKey,
        revision: call.revision,
      });
      const failure = failures.get(call.method);
      if (failure) {
        failures.delete(call.method);
        return simulatedFailure(failure);
      }
      const key = call.idempotencyKey;
      const receipt = key === undefined ? undefined : receipts.get(key);
      if (receipt) {
        return receipt.method === call.method
          ? (receipt.result as ApiResult<never>)
          : refusal(409, 'idempotency_key_reused');
      }
      const result = run();
      if (key !== undefined && result.ok) {
        receipts.set(key, { method: call.method, result });
      }
      return result;
    },
    findColumn,
    findCard,
    onBoard(boardId, run) {
      const board = boards.get(boardId);
      return board ? run(board) : refusal(404, 'not_found');
    },
    onColumn(columnId, run) {
      const found = findColumn(columnId);
      return found ? run(found) : refusal(404, 'not_found');
    },
    onCard(cardId, run) {
      const found = findCard(cardId);
      return found ? run(found) : refusal(404, 'not_found');
    },
  };
}
