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

/** Envia a intenção sobre as colunas e a configuração do quadro. */
export function sendLayoutIntent(params: IntentRequest<LayoutIntent>): Outcome {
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
