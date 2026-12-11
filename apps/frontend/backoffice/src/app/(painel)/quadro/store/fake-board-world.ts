import {
  type ApiErrorKind,
  type ApiResult,
  failed,
} from '@/shared/api/api-result';
import type { ActivityEntryData } from '@/shared/api/card-extras-contract';

import { refusal } from './fake-board-records';
import { createFakeBoards, type FakeBoards } from './fake-board-state';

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
  readonly allowedActions?: readonly string[];
}

export interface FakePerson {
  readonly personId: string;
  readonly name: string;
}

export interface FailNextParams {
  readonly method: string;
  readonly failure: SimulatedFailure;
}

export interface HandleParams<T> {
  readonly call: ReceivedCall;
  readonly run: () => ApiResult<T>;
}

export interface ActivityOfCard {
  readonly cardId: string;
  /** Do registro mais recente ao mais antigo, como o teste semeou. */
  readonly entries: readonly ActivityEntryData[];
}

/** O registro das chamadas e o que todas as rotas simuladas fazem: registrar a chamada, falhar e repetir o recibo. */
interface FakeCalls {
  readonly calls: readonly ReceivedCall[];
  readonly failNext: (params: FailNextParams) => void;
  readonly handle: <T>(params: HandleParams<T>) => Promise<ApiResult<T>>;
}

/** O estado compartilhado pelas rotas simuladas: os quadros, as chamadas, os membros, o histórico e a sequência. */
export interface FakeWorld extends FakeBoards, FakeCalls {
  readonly members: () => readonly FakePerson[];
  readonly setMembers: (members: readonly FakePerson[]) => void;
  readonly activity: (cardId: string) => readonly ActivityEntryData[];
  readonly setActivity: (params: ActivityOfCard) => void;
  /** Itens por página nas leituras paginadas. */
  readonly pageSize: () => number;
  readonly setPageSize: (size: number) => void;
  /** O próximo número da sequência, que dá o id e o número de cada coisa criada. */
  readonly sequence: () => number;
  readonly nextId: (prefix: string) => string;
  /** O instante de cada registro, que avança um segundo a cada chamada. */
  readonly now: () => string;
}

interface Receipt {
  readonly method: string;
  readonly result: ApiResult<unknown>;
}

const FIRST_INSTANT = Date.UTC(2026, 11, 1, 12, 0, 0);
const ONE_SECOND = 1000;
const DEFAULT_PAGE_SIZE = 20;

function simulatedFailure<T>(failure: SimulatedFailure): ApiResult<T> {
  if (failure.code === undefined) {
    return failed({ kind: failure.kind, status: failure.status });
  }
  return refusal({
    status: failure.status ?? 500,
    code: failure.code,
    allowedActions: failure.allowedActions,
  });
}

function createFakeCalls(): FakeCalls {
  const calls: ReceivedCall[] = [];
  const failures = new Map<string, SimulatedFailure>();
  const receipts = new Map<string, Receipt>();

  return {
    calls,
    failNext: ({ method, failure }) => {
      failures.set(method, failure);
    },
    async handle({ call, run }) {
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
          : refusal({ status: 409, code: 'idempotency_key_reused' });
      }
      const result = run();
      if (key !== undefined && result.ok) {
        receipts.set(key, { method: call.method, result });
      }
      return result;
    },
  };
}

export function createFakeWorld(): FakeWorld {
  const activity = new Map<string, readonly ActivityEntryData[]>();
  let members: readonly FakePerson[] = [];
  let pageSize = DEFAULT_PAGE_SIZE;
  let counter = 0;
  let ticks = 0;

  function sequence(): number {
    counter += 1;
    return counter;
  }

  return {
    ...createFakeBoards(),
    ...createFakeCalls(),
    members: () => members,
    setMembers: (next) => {
      members = next;
    },
    activity: (cardId) => activity.get(cardId) ?? [],
    setActivity: ({ cardId, entries }) => {
      activity.set(cardId, entries);
    },
    pageSize: () => pageSize,
    setPageSize: (size) => {
      pageSize = size;
    },
    sequence,
    nextId: (prefix) => `${prefix}-${sequence()}`,
    now() {
      ticks += 1;
      return new Date(FIRST_INSTANT + ticks * ONE_SECOND).toISOString();
    },
  };
}
