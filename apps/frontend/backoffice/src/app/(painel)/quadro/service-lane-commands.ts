import type { BoardCommands } from './board-commands';
import { visibleLanes } from './model/lane-state';
import type { ServiceCommandKit } from './service-command-kit';

/** As colunas do quadro: criar, renomear, remover, limitar, esconder e travar. */
export type ServiceLaneCommands = Pick<
  BoardCommands,
  | 'addLane'
  | 'renameLane'
  | 'removeLane'
  | 'setWipLimit'
  | 'setLaneHidden'
  | 'showAllLanes'
  | 'setLaneLocked'
>;

/** Os comandos das colunas no serviço `board`; a última coluna à vista não some. */
export function serviceLaneCommands(
  kit: ServiceCommandKit,
): ServiceLaneCommands {
  const { board, fire, create } = kit;
  return {
    addLane: (title) => {
      const name = title.trim();
      if (!name) {
        return Promise.resolve(undefined);
      }
      return create({ kind: 'add-column', name });
    },
    renameLane: ({ laneId, title }) => {
      const name = title.trim();
      if (!name) {
        return;
      }
      fire({ kind: 'rename-column', columnId: laneId, name });
    },
    removeLane: ({ laneId, moveCardsTo }) => {
      const lane = board.lanes.find((candidate) => candidate.id === laneId);
      if (moveCardsTo !== undefined) {
        for (const card of lane?.cards ?? []) {
          fire({ kind: 'move-card', cardId: card.id, columnId: moveCardsTo });
        }
      }
      fire({ kind: 'remove-column', columnId: laneId });
    },
    setWipLimit: ({ laneId, limit, strict }) =>
      fire({
        kind: 'wip-limit',
        columnId: laneId,
        limit: limit ?? null,
        strict: strict === true,
      }),
    setLaneHidden: ({ laneId, hidden }) => {
      const shown = visibleLanes(board.lanes);
      const lastShown = shown.length === 1 && shown[0]?.id === laneId;
      if (hidden && lastShown) {
        return;
      }
      fire({ kind: 'show-column', columnId: laneId, hidden });
    },
    showAllLanes: () => {
      for (const lane of board.lanes) {
        if (lane.hidden) {
          fire({ kind: 'show-column', columnId: lane.id, hidden: false });
        }
      }
    },
    setLaneLocked: ({ laneId, locked }) =>
      fire({ kind: 'lock-column', columnId: laneId, locked }),
  };
}
