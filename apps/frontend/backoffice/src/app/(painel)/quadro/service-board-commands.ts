import type { BoardCommands } from './board-commands';
import type { Board } from './model/board';
import { moveCardToLane } from './model/cards';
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

interface LaneMoveParams {
  readonly board: Board;
  readonly cardId: string;
  readonly laneId: string;
}

/** O quadro com o card no fim de outra coluna, levado pelo painel ou pelas raias. */
function boardAfterLaneMove(params: LaneMoveParams): Board {
  const { board, cardId, laneId } = params;
  const lanes = moveCardToLane({ lanes: board.lanes, cardId, laneId });
  return { ...board, lanes };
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
    ...serviceLaneCommands(kit),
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
      const after = boardAfterLaneMove({ board, cardId, laneId });
      const refusal = transitionRefusal({ before: board, after });
      if (refusal !== undefined) {
        refuse(refusal);
        return;
      }
      fire({ kind: 'move-card', cardId, columnId: laneId });
      process.react({ before: board, after });
    },
  };
}
