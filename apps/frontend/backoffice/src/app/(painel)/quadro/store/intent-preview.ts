import { type Board, type BoardLane, findCard } from '../model/board';
import type { BoardIntent } from './board-intents';
import { withCardPlaced, withColumnAt } from './service-board';

function laneUpdate(
  board: Board,
  columnId: string,
  update: Partial<BoardLane>,
): Board {
  return {
    ...board,
    lanes: board.lanes.map((lane) =>
      lane.id === columnId ? { ...lane, ...update } : lane,
    ),
  };
}

function previewMove(
  board: Board,
  intent: Extract<BoardIntent, { kind: 'move-card' }>,
): Board {
  const found = findCard({ lanes: board.lanes, cardId: intent.cardId });
  if (!found) {
    return board;
  }
  return withCardPlaced(board, {
    card: found.card,
    laneId: intent.columnId,
    placement:
      intent.beforeCardId === undefined
        ? { kind: 'end' }
        : { kind: 'before', cardId: intent.beforeCardId },
  });
}

function previewEdit(
  board: Board,
  intent: Extract<BoardIntent, { kind: 'edit-card' }>,
): Board {
  const found = findCard({ lanes: board.lanes, cardId: intent.cardId });
  if (!found) {
    return board;
  }
  const card = {
    ...found.card,
    title: intent.title ?? found.card.title,
    description:
      intent.description === undefined
        ? found.card.description
        : (intent.description ?? undefined),
  };
  return withCardPlaced(board, {
    card,
    laneId: found.lane.id,
    placement: { kind: 'keep' },
  });
}

/**
 * O quadro como a tela o mostra enquanto a intenção não volta do serviço. Criar e remover esperam a resposta, porque
 * é o serviço quem dá o id e quem confere se pode.
 */
export function previewIntent(board: Board, intent: BoardIntent): Board {
  switch (intent.kind) {
    case 'move-card':
      return previewMove(board, intent);
    case 'edit-card':
      return previewEdit(board, intent);
    case 'move-column':
      return withColumnAt(board, intent.columnId, intent.index);
    case 'rename-column':
      return laneUpdate(board, intent.columnId, { title: intent.name });
    case 'show-column':
      return laneUpdate(board, intent.columnId, { hidden: intent.hidden });
    case 'lock-column':
      return laneUpdate(board, intent.columnId, { locked: intent.locked });
    case 'wip-limit':
      return laneUpdate(board, intent.columnId, {
        wipLimit: intent.limit ?? undefined,
        wipStrict: intent.limit === null ? undefined : intent.strict,
      });
    case 'done-column':
      return {
        ...board,
        config: { ...board.config, doneLaneId: intent.columnId ?? undefined },
      };
    case 'rule':
      return {
        ...board,
        config: {
          ...board.config,
          rules: { ...board.config.rules, [intent.rule]: intent.enabled },
        },
      };
    case 'code-prefix':
      return {
        ...board,
        config: { ...board.config, keyPrefix: intent.codePrefix },
      };
    default:
      return board;
  }
}
