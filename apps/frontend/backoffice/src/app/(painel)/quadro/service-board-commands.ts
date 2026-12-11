import type { BoardCommands } from './board-commands';
import type { Board } from './model/board';
import { serviceConfigure } from './service-board-configure';
import { serviceCardCommands } from './service-card-commands';
import { serviceCatalogCommands } from './service-catalog-commands';
import { createCommandKit, typedText } from './service-command-kit';
import { serviceLaneCommands } from './service-lane-commands';
import {
  type IntentSender,
  serviceProcessCommands,
} from './service-process-commands';
import { serviceTreeCommands } from './service-tree-commands';
import type { BoardCommandStore } from './store/board-store';
import { moveIntentOf } from './store/lanes-move';

export interface ServiceBoardCommandsParams {
  readonly store: Pick<BoardCommandStore, 'send' | 'snapshot'>;
  /** O quadro como está na tela agora. */
  readonly board: Board;
  /** Avisa a tela da recusa, com o motivo em uma frase. */
  readonly refuse: (text: string) => void;
  /** Mostra ou esconde a coluna de arquivados, preferência só desta tela. */
  readonly setArchiveLaneHidden: (hidden: boolean) => void;
  /** Relê um card do serviço, sem passar pela fila de intenções. */
  readonly rereadCard: (cardId: string) => Promise<void>;
}

export function serviceBoardCommands(
  params: ServiceBoardCommandsParams,
): BoardCommands {
  const { store, board, refuse } = params;
  const sender: IntentSender = { store, refuse };
  const kit = createCommandKit({ board, sender });
  const { fire, create } = kit;
  return {
    ...serviceProcessCommands(sender),
    ...serviceCardCommands(kit),
    ...serviceCatalogCommands(kit),
    ...serviceTreeCommands(kit),
    configure: serviceConfigure({ store, board, refuse }),
    setLanes: (change) => {
      const intent = moveIntentOf({ before: board.lanes, after: change.lanes });
      if (intent !== null) {
        fire(intent);
      }
      return true;
    },
    ...serviceLaneCommands(kit),
    setArchiveLaneHidden: params.setArchiveLaneHidden,
    rereadCard: (cardId) => {
      void params.rereadCard(cardId);
    },

    addCard: async ({ laneId, title, parentId }) => {
      if (!title.trim()) {
        return undefined;
      }
      return create({ kind: 'add-card', columnId: laneId, title, parentId });
    },
    updateCard: ({ cardId, patch }) => {
      const title = typedText(patch.title);
      if (title === undefined && patch.description === undefined) {
        return;
      }
      fire({
        kind: 'edit-card',
        cardId,
        title,
        description: patch.description,
      });
    },
    moveCardToLane: ({ cardId, laneId }) => {
      fire({ kind: 'move-card', cardId, columnId: laneId });
    },
  };
}
