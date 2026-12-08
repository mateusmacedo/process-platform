import type { BoardIntent } from './board-intents';
import {
  acceptColumn,
  acceptRemoval,
  acceptSummary,
  type IntentRequest,
  type Outcome,
} from './intent-acceptance';
import { boardRevisionKey, columnRevisionKey } from './revision-book';
import {
  withAddedColumn,
  withColumn,
  withColumnAt,
  withoutColumn,
} from './service-board';

/** As intenções sobre as colunas, as regras, a coluna de conclusão e o prefixo do código. */
export type LayoutIntent = Extract<
  BoardIntent,
  {
    readonly kind:
      | 'add-column'
      | 'rename-column'
      | 'remove-column'
      | 'move-column'
      | 'show-column'
      | 'lock-column'
      | 'wip-limit'
      | 'done-column'
      | 'rule'
      | 'code-prefix';
  }
>;

/** As intenções sobre a configuração do quadro, que o serviço responde com o resumo dele. */
type BoardSettingIntent = Extract<
  LayoutIntent,
  { readonly kind: 'done-column' | 'rule' | 'code-prefix' }
>;

type ColumnIntent = Exclude<LayoutIntent, BoardSettingIntent>;

function sendColumnIntent(params: IntentRequest<ColumnIntent>): Outcome {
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
      return acceptRemoval({
        sent: api.board.removeColumn({
          ...onBoard,
          columnId: intent.columnId,
          revision: revisions.of(columnRevisionKey(intent.columnId)),
        }),
        apply: (board) => withoutColumn({ board, columnId: intent.columnId }),
      });
    case 'move-column':
      return acceptColumn({
        scope,
        sent: api.board.moveColumn({
          ...onBoard,
          columnId: intent.columnId,
          index: intent.index,
        }),
        apply: ({ board, column }) =>
          withColumn({
            board: withColumnAt({
              board,
              columnId: column.id,
              index: intent.index,
            }),
            column,
          }),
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
  }
}

function sendBoardSettingIntent(
  params: IntentRequest<BoardSettingIntent>,
): Outcome {
  const { scope, intent, idempotencyKey } = params;
  const { api, workspaceId, boardId, revisions } = scope;
  const onBoard = { workspaceId, boardId, idempotencyKey };
  switch (intent.kind) {
    case 'done-column':
      return acceptSummary({
        scope,
        sent: api.board.chooseDoneColumn({
          ...onBoard,
          columnId: intent.columnId,
        }),
      });
    case 'rule':
      return acceptSummary({
        scope,
        sent: api.board.chooseRule({
          ...onBoard,
          rule: intent.rule,
          enabled: intent.enabled,
        }),
      });
    case 'code-prefix':
      return acceptSummary({
        scope,
        sent: api.board.changeBoard({
          ...onBoard,
          codePrefix: intent.codePrefix,
          revision: revisions.of(boardRevisionKey(boardId)),
        }),
      });
  }
}

const BOARD_SETTING_KINDS: ReadonlySet<string> = new Set<
  BoardSettingIntent['kind']
>(['done-column', 'rule', 'code-prefix']);

function isBoardSettingIntent(
  intent: LayoutIntent,
): intent is BoardSettingIntent {
  return BOARD_SETTING_KINDS.has(intent.kind);
}

/** Envia a intenção sobre as colunas e a configuração do quadro. */
export function sendLayoutIntent(params: IntentRequest<LayoutIntent>): Outcome {
  const { scope, intent, idempotencyKey } = params;
  if (isBoardSettingIntent(intent)) {
    return sendBoardSettingIntent({ scope, intent, idempotencyKey });
  }
  return sendColumnIntent({ scope, intent, idempotencyKey });
}
