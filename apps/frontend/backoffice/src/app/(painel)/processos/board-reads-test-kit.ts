import { failed, succeeded } from '@/shared/api/api-result';
import type { BoardApi } from '@/shared/api/board-api';
import type { BoardSummary, CardData } from '@/shared/api/board-contract';
import type { OnCard } from '@/shared/api/board-routes';
import type { CardApi } from '@/shared/api/card-api';

/** Um quadro do workspace, como a lista de quadros o devolve, com o que o teste não informar. */
export function testBoard(overrides: Partial<BoardSummary> = {}): BoardSummary {
  return {
    id: 'board-1',
    name: 'Compras',
    codePrefix: 'CP',
    rules: [],
    doneColumnId: null,
    labels: [],
    cardCount: 0,
    revision: 1,
    ...overrides,
  };
}

/** Um cartão como o `board` o devolve, com o que o teste não informar. */
export function testCard(overrides: Partial<CardData> = {}): CardData {
  return {
    id: 'card-1',
    boardId: 'board-1',
    columnId: 'col-1',
    number: 1,
    code: 'CP-1',
    title: 'Pedido de compra',
    description: '',
    typeId: null,
    fields: {},
    labelIds: [],
    dueDate: null,
    dueDone: false,
    checklist: [],
    assigneeId: null,
    attachmentCount: 0,
    parentId: null,
    blockedBy: [],
    relatedCardIds: [],
    children: { total: 0, done: 0 },
    archived: null,
    runId: null,
    startPending: false,
    delegatedTaskId: null,
    capacityWait: null,
    revision: 1,
    ...overrides,
  };
}

/** As leituras do `board` que as telas de processos fazem: a lista de quadros e cada cartão citado. */
export interface BoardReadsFake {
  readonly board: BoardApi;
  readonly cards: CardApi;
}

export interface BoardReadsParams {
  readonly boards?: readonly BoardSummary[];
  readonly cards?: readonly CardData[];
}

/** O `board` simulado só nas leituras de nome das telas de processos; o cartão que não está aqui não é lido. */
export function fakeBoardReads(params: BoardReadsParams = {}): BoardReadsFake {
  const { boards = [], cards = [] } = params;
  const board = {
    listBoards: () =>
      Promise.resolve(succeeded({ items: boards, nextCursor: null })),
  } as unknown as BoardApi;
  const cardApi = {
    viewCard: ({ cardId }: OnCard) => {
      const card = cards.find((item) => item.id === cardId);
      const reading = card
        ? succeeded(card)
        : failed({ kind: 'not-found', status: 404 });
      return Promise.resolve(reading);
    },
  } as unknown as CardApi;
  return { board, cards: cardApi };
}
