import { randomUUID } from 'node:crypto';

import type {
  ActivityRecord,
  AttachmentRecord,
  BoardRecord,
  CardRecord,
  ColumnRecord,
  CommentRecord,
  JsonObject,
} from './records';
import {
  type BoardSeed,
  cardOfSeed,
  cardTypeOfSeed,
  columnOfSeed,
} from './seeds';

const NOT_FOUND = 404;
const DEFAULT_CODE_PREFIX = 'QD';

/** A recusa do `board`, que o fake devolve no corpo de erro do contrato (`{"error":{"code","message"}}`). */
export class BoardRefusal extends Error {
  readonly status: number;
  readonly code: string;

  constructor(status: number, code: string, message: string) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

/** A pessoa do workspace, como `GET /access/workspaces/{id}` a devolve. */
export interface WorkspaceMember {
  readonly personId: string;
  readonly name: string;
  readonly email: string;
  readonly roles: readonly string[];
}

export interface RecordActivityParams {
  readonly card: CardRecord;
  readonly type: string;
  readonly body?: JsonObject;
}

export interface CardTitlesParams {
  readonly columnName: string;
  readonly boardId?: string;
}

/**
 * O estado do `board` simulado num teste: quadros, cards, comentários, anexos e histórico, no formato que o serviço
 * guarda. Cada teste começa com o seu, e os specs semeiam e leem por aqui, no lugar do mock.
 */
export class BoardWorld {
  readonly workspaceId: string;
  readonly boards: BoardRecord[] = [];
  readonly cards: CardRecord[] = [];
  readonly comments: CommentRecord[] = [];
  readonly attachments: AttachmentRecord[] = [];
  readonly activity = new Map<string, ActivityRecord[]>();
  /** As pessoas do workspace ativo, que o painel lê do `access` para o responsável e os autores. */
  readonly members: WorkspaceMember[];
  /** Quem faz os comandos: a pessoa logada no e2e. */
  readonly actor: string;

  constructor(workspaceId: string, members: readonly WorkspaceMember[]) {
    this.workspaceId = workspaceId;
    this.members = [...members];
    this.actor = members[0]?.personId ?? 'person-unknown';
  }

  /** Cria o quadro ou troca o que tem o mesmo `id`, com os cards numerados na ordem em que aparecem. */
  seedBoard(seed: BoardSeed): BoardRecord {
    this.dropBoard(seed.id);
    const board: BoardRecord = {
      id: seed.id,
      workspaceId: seed.workspaceId ?? this.workspaceId,
      name: seed.name,
      codePrefix: seed.codePrefix ?? DEFAULT_CODE_PREFIX,
      rules: [...(seed.rules ?? [])],
      doneColumnId: seed.doneColumnId ?? null,
      labels: (seed.labels ?? []).map((label) => ({ ...label })),
      legacyBindings: null,
      revision: 1,
      columns: seed.columns.map(columnOfSeed),
      cardTypes: (seed.cardTypes ?? []).map(cardTypeOfSeed),
      nextNumber: 1,
    };
    this.boards.push(board);
    for (const column of seed.columns) {
      for (const entry of column.cards ?? []) {
        const cardSeed = typeof entry === 'string' ? { title: entry } : entry;
        const number = board.nextNumber;
        board.nextNumber += 1;
        this.cards.push(
          cardOfSeed({
            seed: cardSeed,
            boardId: board.id,
            columnId: column.id,
            number,
          }),
        );
      }
    }
    return board;
  }

  dropBoard(boardId: string): void {
    const index = this.boards.findIndex((board) => board.id === boardId);
    if (index >= 0) {
      this.boards.splice(index, 1);
    }
    const kept = this.cards.filter((card) => card.boardId !== boardId);
    this.cards.splice(0, this.cards.length, ...kept);
  }

  board(workspaceId: string, boardId: string): BoardRecord {
    const found = this.boards.find(
      (board) => board.id === boardId && board.workspaceId === workspaceId,
    );
    if (found === undefined) {
      throw new BoardRefusal(NOT_FOUND, 'not_found', 'Quadro não encontrado.');
    }
    return found;
  }

  boardOf(card: CardRecord): BoardRecord {
    const found = this.boards.find((board) => board.id === card.boardId);
    if (found === undefined) {
      throw new Error(
        `O card ${card.id} aponta para um quadro que não existe.`,
      );
    }
    return found;
  }

  card(workspaceId: string, cardId: string): CardRecord {
    const found = this.cards.find((card) => card.id === cardId);
    if (
      found === undefined ||
      this.boardOf(found).workspaceId !== workspaceId
    ) {
      throw new BoardRefusal(NOT_FOUND, 'not_found', 'Card não encontrado.');
    }
    return found;
  }

  column(board: BoardRecord, columnId: string): ColumnRecord {
    const found = board.columns.find((column) => column.id === columnId);
    if (found === undefined) {
      throw new BoardRefusal(NOT_FOUND, 'not_found', 'Coluna não encontrada.');
    }
    return found;
  }

  /** Os cards vivos da coluna, na ordem da tela. */
  columnCards(board: BoardRecord, columnId: string): CardRecord[] {
    const inColumn = this.cards.filter(
      (card) =>
        card.boardId === board.id &&
        card.columnId === columnId &&
        card.archived === null,
    );
    return inColumn.sort((left, right) => left.position - right.position);
  }

  childrenOf(cardId: string): CardRecord[] {
    return this.cards.filter((card) => card.parentId === cardId);
  }

  /** O card e todos os descendentes, o card primeiro. */
  treeOf(card: CardRecord): CardRecord[] {
    const tree: CardRecord[] = [card];
    for (const child of this.childrenOf(card.id)) {
      tree.push(...this.treeOf(child));
    }
    return tree;
  }

  recordActivity({ card, type, body = {} }: RecordActivityParams): void {
    const entries = this.activity.get(card.id) ?? [];
    entries.unshift({
      eventId: randomUUID(),
      type,
      occurredAt: new Date().toISOString(),
      actor: this.actor,
      correlationId: randomUUID(),
      causationId: null,
      body,
    });
    this.activity.set(card.id, entries);
  }

  /** Os títulos dos cards vivos de uma coluna, como o serviço guardou; sem `boardId`, o primeiro quadro. */
  cardTitles({ columnName, boardId }: CardTitlesParams): string[] {
    const board =
      boardId === undefined
        ? this.boards[0]
        : this.board(this.workspaceId, boardId);
    const column = board?.columns.find(
      (candidate) => candidate.name === columnName,
    );
    if (board === undefined || column === undefined) {
      return [];
    }
    return this.columnCards(board, column.id).map((card) => card.title);
  }

  /** O card pelo título exato, em qualquer quadro; `undefined` sem ele. */
  cardByTitle(title: string): CardRecord | undefined {
    return this.cards.find((card) => card.title === title);
  }
}
