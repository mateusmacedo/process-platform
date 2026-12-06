import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { BoardApi } from '@/shared/api/board-api';
import type { BoardSummary, ColumnData } from '@/shared/api/board-contract';
import type { CardApi } from '@/shared/api/card-api';

import type { Board } from '../model/board';
import type { BoardIntent } from './board-intents';
import {
  boardRevisionKey,
  cardRevisionKey,
  columnRevisionKey,
  type RevisionBook,
} from './revision-book';
import {
  type CardPlacement,
  withAddedColumn,
  withCard,
  withColumn,
  withColumnAt,
  withoutColumn,
  withSummary,
} from './service-board';

/** As rotas do `board` que o quadro usa: o quadro e as colunas, e os cartões. */
export interface BoardServiceApi {
  readonly board: BoardApi;
  readonly cards: CardApi;
}

/** O quadro aberto, no workspace dele, e as revisões já lidas. */
export interface BoardScope {
  readonly api: BoardServiceApi;
  readonly workspaceId: string;
  readonly boardId: string;
  readonly revisions: RevisionBook;
}

/** O que o serviço aceitou: como o quadro fica e o id do que a intenção criou. */
export interface Accepted {
  readonly apply: (board: Board) => Board;
  readonly createdId?: string;
}

export interface SendIntentParams {
  readonly scope: BoardScope;
  readonly intent: BoardIntent;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

type Outcome = Promise<ApiResult<Accepted>>;

type CardIntent = Extract<
  BoardIntent,
  { readonly kind: 'add-card' | 'edit-card' | 'move-card' }
>;

type LayoutIntent = Exclude<BoardIntent, CardIntent>;

interface IntentRequest<T extends BoardIntent> {
  readonly scope: BoardScope;
  readonly intent: T;
  readonly idempotencyKey: string;
}

function isCardIntent(intent: BoardIntent): intent is CardIntent {
  return (
    intent.kind === 'add-card' ||
    intent.kind === 'edit-card' ||
    intent.kind === 'move-card'
  );
}

async function acceptSummary(
  scope: BoardScope,
  sent: Promise<ApiResult<BoardSummary>>,
): Outcome {
  const result = await sent;
  if (!result.ok) {
    return result;
  }
  const summary = result.value;
  scope.revisions.note(boardRevisionKey(summary.id), summary.revision);
  return succeeded({ apply: (board) => withSummary(board, summary) });
}

interface ColumnAcceptance {
  readonly scope: BoardScope;
  readonly sent: Promise<ApiResult<ColumnData>>;
  readonly apply?: (board: Board, column: ColumnData) => Board;
  readonly created?: boolean;
}

async function acceptColumn(params: ColumnAcceptance): Outcome {
  const { scope, sent, apply = withColumn, created = false } = params;
  const result = await sent;
  if (!result.ok) {
    return result;
  }
  const column = result.value;
  scope.revisions.note(columnRevisionKey(column.id), column.revision);
  return succeeded({
    apply: (board) => apply(board, column),
    createdId: created ? column.id : undefined,
  });
}

async function acceptRemoval(
  sent: Promise<ApiResult<void>>,
  apply: (board: Board) => Board,
): Outcome {
  const result = await sent;
  return result.ok ? succeeded({ apply }) : result;
}

function sendCardIntent(params: IntentRequest<CardIntent>): Outcome {
  const { scope, intent, idempotencyKey } = params;
  const { api, workspaceId, boardId, revisions } = scope;
  const accept = async (
    sent: ReturnType<CardApi['createCard']>,
    placement: CardPlacement,
  ): Outcome => {
    const result = await sent;
    if (!result.ok) {
      return result;
    }
    const card = result.value;
    revisions.note(cardRevisionKey(card.id), card.revision);
    return succeeded({
      apply: (board) => withCard(board, card, placement),
      createdId: intent.kind === 'add-card' ? card.id : undefined,
    });
  };
  switch (intent.kind) {
    case 'add-card':
      return accept(
        api.cards.createCard({
          workspaceId,
          boardId,
          columnId: intent.columnId,
          title: intent.title,
          parentId: intent.parentId,
          idempotencyKey,
        }),
        { kind: 'end' },
      );
    case 'edit-card':
      return accept(
        api.cards.editCard({
          workspaceId,
          cardId: intent.cardId,
          title: intent.title,
          description: intent.description,
          revision: revisions.of(cardRevisionKey(intent.cardId)),
          idempotencyKey,
        }),
        { kind: 'keep' },
      );
    case 'move-card':
      return accept(
        api.cards.moveCard({
          workspaceId,
          cardId: intent.cardId,
          columnId: intent.columnId,
          beforeCardId: intent.beforeCardId,
          idempotencyKey,
        }),
        intent.beforeCardId === undefined
          ? { kind: 'end' }
          : { kind: 'before', cardId: intent.beforeCardId },
      );
  }
}

function sendLayoutIntent(params: IntentRequest<LayoutIntent>): Outcome {
  const { scope, intent, idempotencyKey } = params;
  const { api, workspaceId, boardId, revisions } = scope;
  const onBoard = { workspaceId, boardId, idempotencyKey };
  switch (intent.kind) {
    case 'add-column':
      return acceptColumn({
        scope,
        sent: api.board.addColumn({ ...onBoard, name: intent.name }),
        apply: withAddedColumn,
        created: true,
      });
    case 'rename-column':
      return acceptColumn({
        scope,
        sent: api.board.renameColumn({
          ...onBoard,
          columnId: intent.columnId,
          name: intent.name,
          revision: revisions.of(columnRevisionKey(intent.columnId)),
        }),
      });
    case 'remove-column':
      return acceptRemoval(
        api.board.removeColumn({
          ...onBoard,
          columnId: intent.columnId,
          revision: revisions.of(columnRevisionKey(intent.columnId)),
        }),
        (board) => withoutColumn(board, intent.columnId),
      );
    case 'move-column':
      return acceptColumn({
        scope,
        sent: api.board.moveColumn({
          ...onBoard,
          columnId: intent.columnId,
          index: intent.index,
        }),
        apply: (board, column) =>
          withColumn(withColumnAt(board, column.id, intent.index), column),
      });
    case 'show-column':
      return acceptColumn({
        scope,
        sent: api.board.showColumn({
          ...onBoard,
          columnId: intent.columnId,
          hidden: intent.hidden,
        }),
      });
    case 'lock-column':
      return acceptColumn({
        scope,
        sent: api.board.lockColumn({
          ...onBoard,
          columnId: intent.columnId,
          locked: intent.locked,
        }),
      });
    case 'wip-limit':
      return acceptColumn({
        scope,
        sent: api.board.chooseWipLimit({
          ...onBoard,
          columnId: intent.columnId,
          limit: intent.limit,
          strict: intent.strict,
        }),
      });
    case 'done-column':
      return acceptSummary(
        scope,
        api.board.chooseDoneColumn({ ...onBoard, columnId: intent.columnId }),
      );
    case 'rule':
      return acceptSummary(
        scope,
        api.board.chooseRule({
          ...onBoard,
          rule: intent.rule,
          enabled: intent.enabled,
        }),
      );
    case 'code-prefix':
      return acceptSummary(
        scope,
        api.board.changeBoard({
          ...onBoard,
          codePrefix: intent.codePrefix,
          revision: revisions.of(boardRevisionKey(boardId)),
        }),
      );
  }
}

/** Envia a intenção como o comando dela e diz como o quadro fica com a resposta. */
export function sendIntent(params: SendIntentParams): Outcome {
  const { scope, intent, idempotencyKey } = params;
  if (isCardIntent(intent)) {
    return sendCardIntent({ scope, intent, idempotencyKey });
  }
  return sendLayoutIntent({ scope, intent, idempotencyKey });
}
