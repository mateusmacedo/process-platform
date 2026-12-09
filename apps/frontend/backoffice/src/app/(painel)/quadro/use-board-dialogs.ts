import { useRef, useState } from 'react';
import type { BoardCommands } from './board-commands';
import type { Announce } from './board-notices';
import type {
  BoardDialog,
  BoardDialogHandlers,
  BoardDialogRequest,
} from './dialogs/board-dialogs';
import type { LaneRemoval } from './dialogs/lane-dialogs';
import type { BoardLane } from './model/board';
import type { BoardFocus } from './use-board-focus';

interface FocusAfterRemovalParams {
  readonly lanes: readonly BoardLane[];
  readonly removal: LaneRemoval;
}

/** Coluna que recebe o foco quando outra é excluída: a que recebeu os cards ou, se não, uma vizinha. */
function laneToFocusAfterRemoval(
  params: FocusAfterRemovalParams,
): string | undefined {
  const { lanes, removal } = params;
  if (removal.moveCardsTo !== undefined) {
    return removal.moveCardsTo;
  }
  const index = lanes.findIndex((lane) => lane.id === removal.laneId);
  const neighbor = lanes[index - 1] ?? lanes[index + 1];
  return neighbor?.id;
}

export interface UseBoardDialogsParams {
  readonly lanes: readonly BoardLane[];
  readonly commands: Pick<BoardCommands, 'setWipLimit' | 'removeLane'>;
  readonly announce: Announce;
  readonly focus: Pick<BoardFocus, 'focusMarked'>;
}

export interface BoardDialogsState {
  readonly dialog: BoardDialog | null;
  readonly handlers: BoardDialogHandlers;
  readonly requestLimit: (laneId: string) => void;
  readonly requestLaneRemoval: (laneId: string) => void;
}

/**
 * Janelas de confirmação do quadro: limite da coluna e exclusão de coluna.
 *
 * NOTE: `close` fecha a janela; quando ela termina de sair, o foco vai para o título de `focusLaneId`.
 *
 * NOTE: `dialogLaneId` devolve a coluna da janela aberta, que volta a ter o foco quando a janela é cancelada.
 */
export function useBoardDialogs(
  params: UseBoardDialogsParams,
): BoardDialogsState {
  const { lanes, commands, announce, focus } = params;
  const [dialog, setDialog] = useState<BoardDialog | null>(null);
  const openCount = useRef(0);

  function open(request: BoardDialogRequest) {
    openCount.current += 1;
    setDialog({ key: openCount.current, open: true, request });
  }

  function close(focusLaneId: string | undefined) {
    setDialog((current) => current && { ...current, open: false, focusLaneId });
  }

  function findLane(laneId: string): BoardLane | undefined {
    return lanes.find((lane) => lane.id === laneId);
  }

  function requestLimit(laneId: string) {
    const lane = findLane(laneId);
    if (lane) {
      open({ kind: 'limit', lane });
    }
  }

  function requestLaneRemoval(laneId: string) {
    const lane = findLane(laneId);
    if (lane) {
      open({ kind: 'remove-lane', lane });
    }
  }

  function dialogLaneId(): string | undefined {
    const request = dialog?.request;
    if (request?.kind === 'limit' || request?.kind === 'remove-lane') {
      return request.lane.id;
    }
    return undefined;
  }

  const handlers: BoardDialogHandlers = {
    onSaveLimit: (change) => {
      commands.setWipLimit(change);
      close(change.laneId);
    },
    onRemoveLane: (removal) => {
      const lane = findLane(removal.laneId);
      commands.removeLane(removal);
      close(laneToFocusAfterRemoval({ lanes, removal }));
      announce(`Coluna ${lane?.title} excluída.`);
    },
    onCancel: () => close(dialogLaneId()),
    onClosed: (focusLaneId) => {
      if (focusLaneId) {
        focus.focusMarked({ attribute: 'data-lane-title', id: focusLaneId });
      }
    },
  };

  return {
    dialog,
    handlers,
    requestLimit,
    requestLaneRemoval,
  };
}
