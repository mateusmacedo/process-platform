import type { Board, BoardLane } from '../model/board';
import {
  type BoardIntentParams,
  previewCardIntent,
} from './card-intent-preview';
import { withColumnAt } from './service-board';

interface LaneUpdateParams {
  readonly board: Board;
  readonly columnId: string;
  readonly update: Partial<BoardLane>;
}

function laneUpdate({ board, columnId, update }: LaneUpdateParams): Board {
  return {
    ...board,
    lanes: board.lanes.map((lane) =>
      lane.id === columnId ? { ...lane, ...update } : lane,
    ),
  };
}

function previewCatalogIntent({ board, intent }: BoardIntentParams): Board {
  switch (intent.kind) {
    case 'edit-label':
      return {
        ...board,
        labels: board.labels.map((label) =>
          label.id === intent.labelId
            ? {
                ...label,
                name: intent.name ?? label.name,
                color: intent.color ?? label.color,
              }
            : label,
        ),
      };
    case 'edit-card-type':
      return {
        ...board,
        config: {
          ...board.config,
          cardTypes: board.config.cardTypes?.map((type) =>
            type.id === intent.typeId
              ? {
                  ...type,
                  name: intent.name ?? type.name,
                  color: intent.color ?? type.color,
                }
              : type,
          ),
        },
      };
    default:
      return previewCardIntent({ board, intent });
  }
}

/**
 * O quadro como a tela o mostra enquanto a intenção não volta do serviço: mover, reordenar, editar o texto, os campos,
 * as etiquetas, o prazo, o responsável, o checklist e o tipo do card, e as políticas e os nomes da coluna, do quadro e
 * dos catálogos. Criar, remover, arquivar, copiar e as relações esperam a resposta, porque é o serviço quem dá o id e
 * quem confere se pode.
 */
export function previewIntent({ board, intent }: BoardIntentParams): Board {
  switch (intent.kind) {
    case 'move-column':
      return withColumnAt({
        board,
        columnId: intent.columnId,
        index: intent.index,
      });
    case 'rename-column':
      return laneUpdate({
        board,
        columnId: intent.columnId,
        update: { title: intent.name },
      });
    case 'show-column':
      return laneUpdate({
        board,
        columnId: intent.columnId,
        update: { hidden: intent.hidden },
      });
    case 'lock-column':
      return laneUpdate({
        board,
        columnId: intent.columnId,
        update: { locked: intent.locked },
      });
    case 'wip-limit':
      return laneUpdate({
        board,
        columnId: intent.columnId,
        update: {
          wipLimit: intent.limit ?? undefined,
          wipStrict: intent.limit === null ? undefined : intent.strict,
        },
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
      return previewCatalogIntent({ board, intent });
  }
}
