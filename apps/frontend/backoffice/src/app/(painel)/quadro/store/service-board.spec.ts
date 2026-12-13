import type { BoardDetails, CardData } from '@/shared/api/board-contract';

import type { Board } from '../model/board';
import { previewIntent } from './intent-preview';
import { boardFromService, withColumnAt, withLayout } from './service-board';
import { cardFromService, withCardPlaced, withLanePage } from './service-cards';

const DETAILS: BoardDetails = {
  id: 'b-1',
  name: 'Compras',
  codePrefix: 'CP',
  rules: ['doneWaitsBlockers'],
  doneColumnId: null,
  labels: [{ id: 'l-1', name: 'Urgente', color: 'danger' }],
  cardCount: 2,
  revision: 3,
  columns: [
    {
      id: 'a',
      name: 'A',
      wip: null,
      hidden: false,
      locked: false,
      cardCount: 2,
      revision: 1,
    },
    {
      id: 'b',
      name: 'B',
      wip: { limit: 2, strict: false },
      hidden: true,
      locked: false,
      cardCount: 0,
      revision: 1,
    },
  ],
  cardTypes: [
    {
      id: 't-1',
      name: 'Bug',
      color: 'warning',
      fields: {},
      cardCount: 0,
      revision: 1,
    },
  ],
};

interface CardParams {
  readonly id: string;
  readonly columnId?: string;
}

function card({ id, columnId = 'a' }: CardParams): CardData {
  return {
    id,
    boardId: 'b-1',
    columnId,
    number: 1,
    code: 'CP-1',
    title: id,
    description: '',
    typeId: 't-1',
    fields: {},
    labelIds: [],
    dueDate: '2026-12-10',
    dueDone: false,
    checklist: [],
    assigneeId: null,
    attachmentCount: 0,
    parentId: 'k-0',
    blockedBy: [],
    relatedCardIds: [],
    children: { total: 0, done: 0 },
    archived: null,
    runId: null,
    startPending: false,
    delegatedTaskId: null,
    capacityWait: null,
    revision: 1,
  };
}

function loaded(): Board {
  return withLanePage({
    board: boardFromService(DETAILS),
    columnId: 'a',
    cards: [card({ id: 'k-1' }), card({ id: 'k-2' })],
    page: { kind: 'ready', hasMore: false },
  });
}

describe('boardFromService', () => {
  it('monta as colunas por ler, o resumo e o catálogo do quadro', () => {
    const board = boardFromService(DETAILS);

    expect(board.lanes[1]).toMatchObject({
      title: 'B',
      wipLimit: 2,
      wipStrict: false,
      hidden: true,
      cards: [],
      page: { kind: 'loading' },
    });
    expect(board.config).toMatchObject({
      keyPrefix: 'CP',
      doneLaneId: undefined,
      rules: { doneWaitsBlockers: true },
      cardTypes: [{ id: 't-1', name: 'Bug', color: 'warning' }],
    });
    expect(board.labels).toEqual(DETAILS.labels);
  });
});

describe('cardFromService', () => {
  it('deixa de fora a descrição vazia e o que veio nulo', () => {
    expect(cardFromService(card({ id: 'k-1' }))).toMatchObject({
      description: undefined,
      assigneeId: undefined,
      typeId: 't-1',
      parentId: 'k-0',
      dueDate: '2026-12-10',
    });
  });
});

describe('withLanePage', () => {
  it('soma a página sem repetir o card que a coluna já mostra', () => {
    const board = withLanePage({
      board: loaded(),
      columnId: 'a',
      cards: [card({ id: 'k-2' }), card({ id: 'k-3' })],
      page: { kind: 'ready', hasMore: false },
    });

    expect(board.lanes[0].cards.map((item) => item.id)).toEqual([
      'k-1',
      'k-2',
      'k-3',
    ]);
  });
});

describe('withLayout', () => {
  it('mantém os cards lidos, acrescenta a coluna nova por ler e tira a que saiu', () => {
    const next = withLayout({
      board: loaded(),
      details: {
        ...DETAILS,
        columns: [
          { ...DETAILS.columns[0], name: 'A2' },
          {
            id: 'c',
            name: 'C',
            wip: null,
            hidden: false,
            locked: false,
            cardCount: 0,
            revision: 1,
          },
        ],
      },
    });

    expect(next.lanes.map((lane) => lane.title)).toEqual(['A2', 'C']);
    expect(next.lanes[0].cards).toHaveLength(2);
    expect(next.lanes[1].page).toEqual({ kind: 'loading' });
  });
});

describe('withColumnAt e withCardPlaced', () => {
  it('não muda o quadro para a coluna que não existe', () => {
    const board = loaded();

    expect(withColumnAt({ board, columnId: 'nenhuma', index: 0 })).toBe(board);
  });

  it('põe no fim o card pedido antes de um card que não está na coluna', () => {
    const board = withCardPlaced({
      board: loaded(),
      card: cardFromService(card({ id: 'k-1' })),
      laneId: 'b',
      placement: { kind: 'before', cardId: 'outro' },
    });

    expect(board.lanes[1].cards.map((item) => item.id)).toEqual(['k-1']);
    expect(board.lanes[1].cardCount).toBe(1);
    expect(board.lanes[0].cardCount).toBe(1);
  });

  it('não conta o card na coluna sem contagem', () => {
    const base = loaded();
    const board = withCardPlaced({
      board: { ...base, lanes: [{ ...base.lanes[0], cardCount: undefined }] },
      card: cardFromService(card({ id: 'k-9' })),
      laneId: 'a',
      placement: { kind: 'end' },
    });

    expect(board.lanes[0].cardCount).toBeUndefined();
  });
});

describe('previewIntent', () => {
  it('não muda o quadro na criação, na remoção nem para card que não está na tela', () => {
    const board = loaded();

    expect(
      previewIntent({ board, intent: { kind: 'add-column', name: 'X' } }),
    ).toBe(board);
    expect(
      previewIntent({
        board,
        intent: { kind: 'remove-column', columnId: 'a' },
      }),
    ).toBe(board);
    expect(
      previewIntent({
        board,
        intent: { kind: 'move-card', cardId: 'x', columnId: 'b' },
      }),
    ).toBe(board);
    expect(
      previewIntent({ board, intent: { kind: 'edit-card', cardId: 'x' } }),
    ).toBe(board);
  });

  it('mostra na hora a edição, o nome da coluna e o limite tirado', () => {
    let board = loaded();
    board = previewIntent({
      board,
      intent: {
        kind: 'edit-card',
        cardId: 'k-1',
        description: 'Nova',
      },
    });
    board = previewIntent({
      board,
      intent: {
        kind: 'rename-column',
        columnId: 'a',
        name: 'Fila',
      },
    });
    board = previewIntent({
      board,
      intent: {
        kind: 'wip-limit',
        columnId: 'b',
        limit: null,
        strict: true,
      },
    });
    board = previewIntent({
      board,
      intent: { kind: 'done-column', columnId: null },
    });

    expect(board.lanes[0]).toMatchObject({ title: 'Fila' });
    expect(board.lanes[0].cards[0]).toMatchObject({
      title: 'k-1',
      description: 'Nova',
    });
    expect(board.lanes[1]).toMatchObject({
      wipLimit: undefined,
      wipStrict: undefined,
    });
    expect(board.config.doneLaneId).toBeUndefined();
  });

  it('tira a descrição com null e mantém o título sem um novo', () => {
    const board = previewIntent({
      board: loaded(),
      intent: {
        kind: 'edit-card',
        cardId: 'k-1',
        description: null,
        title: 'Outro',
      },
    });

    expect(board.lanes[0].cards[0]).toMatchObject({
      title: 'Outro',
      description: undefined,
    });
  });
});
