import type { BoardCommands } from './board-commands';
import type { Board } from './model/board';
import { visibleLanes } from './model/lane-state';
import { serviceConfigure } from './service-board-configure';
import { serviceCardCommands } from './service-card-commands';
import { serviceCatalogCommands } from './service-catalog-commands';
import { createCommandKit } from './service-command-kit';
import {
  type IntentSender,
  serviceProcessCommands,
} from './service-process-commands';
import { serviceTreeCommands } from './service-tree-commands';
import type { BoardCommandStore } from './store/board-store';
import { moveIntentOf } from './store/lanes-move';
import { transitionRefusal } from './store/transition-intents';

export interface ServiceBoardCommandsParams {
  readonly store: Pick<BoardCommandStore, 'send' | 'snapshot'>;
  /** O quadro como está na tela agora. */
  readonly board: Board;
  /** Avisa a tela da recusa, com o motivo em uma frase. */
  readonly refuse: (text: string) => void;
  /** Mostra ou esconde a coluna de arquivados, preferência só desta tela. */
  readonly setArchiveLaneHidden: (hidden: boolean) => void;
}

/**
 * Os comandos da tela sobre o quadro que vive no serviço `board`: cada pedido vira uma intenção, enviada na ordem em
 * que foi feita. O que cria espera o id do serviço; a recusa chega pelo aviso do quadro. Aqui ficam as colunas e o
 * lugar dos cards; o conteúdo, o catálogo, a hierarquia e o processo, nos módulos de cada papel.
 */
export function serviceBoardCommands(
  params: ServiceBoardCommandsParams,
): BoardCommands {
  const { store, board, refuse } = params;
  const sender: IntentSender = { store, refuse };
  const kit = createCommandKit({ board, sender });
  const { fire, create } = kit;
  const process = serviceProcessCommands({ sender, board });

  return {
    ...process.commands,
    ...serviceCardCommands(kit),
    ...serviceCatalogCommands(kit),
    ...serviceTreeCommands(kit),
    configure: serviceConfigure({ store, board, refuse }),
    setLanes: (change) => {
      const after = { ...board, lanes: change.lanes };
      const refusal = transitionRefusal({ before: board, after });
      if (refusal !== undefined) {
        refuse(refusal);
        return false;
      }
      const intent = moveIntentOf({ before: board.lanes, after: change.lanes });
      if (intent !== null) {
        fire(intent);
        process.react({ before: board, after });
      }
      return true;
    },
    addLane: (title) => {
      const name = title.trim();
      if (!name) {
        return Promise.resolve(undefined);
      }
      return create({ kind: 'add-column', name });
    },
    renameLane: ({ laneId, title }) =>
      fire({ kind: 'rename-column', columnId: laneId, name: title }),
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
    setArchiveLaneHidden: params.setArchiveLaneHidden,

    addCard: async ({ laneId, title, parentId }) => {
      if (!title.trim()) {
        return undefined;
      }
      const createdId = await create({
        kind: 'add-card',
        columnId: laneId,
        title,
        parentId,
      });
      const latest = store.snapshot().board;
      if (createdId !== undefined && latest !== null) {
        process.react({ before: board, after: latest });
      }
      return createdId;
    },
    updateCard: ({ cardId, patch }) =>
      fire({
        kind: 'edit-card',
        cardId,
        title: patch.title,
        description: patch.description,
      }),
    moveCardToLane: ({ cardId, laneId }) => {
      fire({ kind: 'move-card', cardId, columnId: laneId });
    },
  };
}
