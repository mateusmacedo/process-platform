import type { Board, BoardCard, BoardLane } from '../model/board';
import {
  type BoardSeed,
  type CardSeed,
  createFakeBoardService,
  type FakeBoardService,
} from './board-service-test-kit';
import type { BoardCommandStore } from './board-store';
import { createCommandBoardStore } from './command-board-store';

export const WORKSPACE_ID = 'w-1';

/** Esquema dos campos do tipo "Pedido": o valor é obrigatório e a nota, não. */
const ORDER_FIELDS = {
  $schema: 'https://json-schema.org/draft/2020-12/schema',
  type: 'object',
  properties: {
    valor: { type: 'number', title: 'Valor' },
    nota: { type: 'string', title: 'Nota' },
  },
  required: ['valor'],
};

/** O quadro de Compras: três colunas, duas etiquetas e dois tipos, um deles com campos. */
export const BOARD_SEED: BoardSeed = {
  id: 'b-1',
  name: 'Compras',
  codePrefix: 'CP',
  labels: [
    { id: 'l-1', name: 'Urgente', color: 'danger' },
    { id: 'l-2', name: 'Fornecedor', color: 'info' },
  ],
  cardTypes: [
    { id: 't-order', name: 'Pedido', color: 'info', fields: ORDER_FIELDS },
    { id: 't-task', name: 'Tarefa' },
  ],
  columns: [
    {
      id: 'todo',
      name: 'A fazer',
      cards: [
        { id: 'k-a', title: 'Papel' },
        { id: 'k-b', title: 'Toner' },
        { id: 'k-c', title: 'Caneta' },
      ],
    },
    {
      id: 'doing',
      name: 'Em andamento',
      cards: [{ id: 'k-d', title: 'Cadeira' }],
    },
    { id: 'done', name: 'Concluído' },
  ],
};

/** O quadro de Compras só com as colunas, e "Em andamento" com limite estrito de um card. */
export const LIMITED_BOARD_SEED: BoardSeed = {
  id: 'b-1',
  name: 'Compras',
  codePrefix: 'CP',
  columns: [
    {
      id: 'todo',
      name: 'A fazer',
      cards: [
        { id: 'k-a', title: 'Papel' },
        { id: 'k-b', title: 'Toner' },
        { id: 'k-c', title: 'Caneta' },
      ],
    },
    {
      id: 'doing',
      name: 'Em andamento',
      wip: { limit: 1, strict: true },
      cards: [{ id: 'k-d', title: 'Cadeira' }],
    },
    { id: 'done', name: 'Concluído' },
  ],
};

/** O quadro de Compras com outros cards na coluna "A fazer". */
export function boardWithTodo(cards: readonly CardSeed[]): BoardSeed {
  const columns = BOARD_SEED.columns ?? [];
  return {
    ...BOARD_SEED,
    columns: columns.map((column) =>
      column.id === 'todo' ? { ...column, cards } : column,
    ),
  };
}

/** Outro quadro do mesmo espaço, com um card para relacionar. */
export const OTHER_BOARD_SEED: BoardSeed = {
  id: 'b-2',
  name: 'Operação',
  codePrefix: 'OP',
  columns: [
    {
      id: 'queue',
      name: 'Fila',
      cards: [{ id: 'k-x', title: 'Pedido externo' }],
    },
  ],
};

export interface StoreSetup {
  readonly service: FakeBoardService;
  readonly store: BoardCommandStore;
}

/** O adaptador por comandos sobre o serviço simulado semeado, com chaves `key-1`, `key-2`... */
export function setupStore(seed: BoardSeed = BOARD_SEED): StoreSetup {
  const service = createFakeBoardService();
  service.seed(seed);
  let keys = 0;
  const store = createCommandBoardStore({
    api: service,
    workspaceId: WORKSPACE_ID,
    boardId: seed.id,
    newKey: () => {
      keys += 1;
      return `key-${keys}`;
    },
  });
  return { service, store };
}

/** O mesmo, com o quadro já lido. */
export async function loadedStore(
  seed: BoardSeed = BOARD_SEED,
): Promise<StoreSetup> {
  const setup = setupStore(seed);
  await setup.store.load();
  return setup;
}

export interface LaneOnScreenParams {
  readonly board: Board | null;
  readonly laneId: string;
}

export function laneOf({
  board,
  laneId,
}: LaneOnScreenParams): BoardLane | undefined {
  return board?.lanes.find((lane) => lane.id === laneId);
}

export function titlesIn(params: LaneOnScreenParams): string[] {
  return laneOf(params)?.cards.map((card) => card.title) ?? [];
}

export function idsIn(params: LaneOnScreenParams): string[] {
  return laneOf(params)?.cards.map((card) => card.id) ?? [];
}

export interface CardOnScreenParams {
  readonly board: Board | null;
  readonly cardId: string;
}

/** O card na tela, em qualquer coluna. */
export function cardOnScreen({
  board,
  cardId,
}: CardOnScreenParams): BoardCard | undefined {
  for (const lane of board?.lanes ?? []) {
    const card = lane.cards.find((item) => item.id === cardId);
    if (card) {
      return card;
    }
  }
  return undefined;
}

export function methods(service: FakeBoardService): string[] {
  return service.calls.map((call) => call.method);
}

export interface MethodsSinceParams {
  readonly service: FakeBoardService;
  readonly after: number;
}

/** Os métodos chamados depois da chamada de número `after`. */
export function methodsSince({ service, after }: MethodsSinceParams): string[] {
  return methods(service).slice(after);
}
