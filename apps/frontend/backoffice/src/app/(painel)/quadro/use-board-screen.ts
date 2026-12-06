import { type RefObject, useId, useRef } from 'react';
import { useIsClient } from '@/shared/hooks/use-is-client';
import type { BoardCommands } from './board-commands';
import { type LockWarning, lockWarning } from './lock-warning';
import type { ArchiveEntry, Board, BoardLane } from './model/board';
import { cardKey } from './model/card-key';
import { cardTypesOf } from './model/card-types';
import { todayIso } from './model/due';
import { visibleLanes } from './model/lane-state';
import type { BoardState } from './use-board';
import type { BoardFeedback } from './use-board-feedback';
import { type BoardFilter, useBoardFilter } from './use-board-filter';
import { type BoardFocus, useBoardFocus } from './use-board-focus';
import { type BoardMoves, useBoardMoves } from './use-board-moves';
import { useBoardShortcuts } from './use-board-shortcuts';
import type { BoardStorage } from './use-board-storage';
import { type BoardView, useBoardView } from './use-board-view';
import { type BoardWindows, useBoardWindows } from './use-board-windows';
import { useCardUrl } from './use-card-url';
import { type CollapsedLanes, useCollapsedLanes } from './use-collapsed-lanes';
import { type ListSortState, useListSort } from './use-list-sort';
import type { PagedReading } from './use-read-pages';

/** Tudo o que a tela do quadro tem: o quadro, os comandos e o estado de cada parte da tela. */
export interface BoardScreen {
  readonly board: Board;
  /** As colunas que estão na tela, sem as ocultas. */
  readonly shown: readonly BoardLane[];
  readonly commands: BoardCommands;
  /** A leitura e a gravação do quadro, com as saídas de cada falha. */
  readonly storage: BoardStorage;
  /** Só no quadro do serviço `board`: lê a página seguinte dos cards da coluna, ou de novo a primeira, depois da falha. */
  readonly loadMore?: (laneId: string) => void;
  /** Só no quadro do serviço `board`: o arquivo, lido aos poucos. */
  readonly archivePages?: PagedReading<ArchiveEntry>;
  readonly feedback: BoardFeedback;
  readonly focus: BoardFocus;
  readonly filter: BoardFilter;
  readonly view: BoardView;
  readonly setView: (change: Partial<BoardView>) => void;
  readonly listSort: ListSortState;
  readonly collapsedLanes: CollapsedLanes;
  readonly blockedByLock: LockWarning;
  readonly moves: BoardMoves;
  readonly windows: BoardWindows;
  readonly searchRef: RefObject<HTMLInputElement | null>;
  /** Id do texto com as instruções de uso, que as alças de mover citam. */
  readonly instructionsId: string;
  /** A página já montou no navegador; antes disso não há relógio nem área de transferência. */
  readonly isClient: boolean;
  /** Hoje (`AAAA-MM-DD`), só depois de montar no navegador. */
  readonly today: string | undefined;
}

export interface UseBoardScreenParams {
  /** O quadro, os comandos e a gravação, de quem guarda o quadro. */
  readonly state: BoardState;
  /** Os avisos da tela, os mesmos que recebem a recusa dos comandos. */
  readonly feedback: BoardFeedback;
  /** Chave do quadro no navegador, onde ficam as preferências de tela. */
  readonly storageKey?: string;
  /** Id do quadro desta tela, quando ela é um de vários quadros: o endereço que pede outro não é dela. */
  readonly boardId?: string;
}

/** Monta o estado da tela do quadro, ligando cada parte às que ela precisa. */
export function useBoardScreen(params: UseBoardScreenParams): BoardScreen {
  const { state, feedback } = params;
  const { board, loaded, storage, commands } = state;
  const { lanes } = board;
  const { keyPrefix } = board.config;
  const shown = visibleLanes(lanes);
  const isClient = useIsClient();
  const searchRef = useRef<HTMLInputElement>(null);
  const instructionsId = useId();

  const focus = useBoardFocus();
  const filter = useBoardFilter({
    labels: board.labels,
    types: cardTypesOf(board),
    keyPrefix,
    lanes,
  });
  const { view, setView } = useBoardView(params.storageKey);
  const listSort = useListSort();
  const collapsedLanes = useCollapsedLanes(params.storageKey);
  const blockedByLock = lockWarning({ lanes, notify: feedback.notify });

  const moves = useBoardMoves({
    lanes,
    shown,
    collapsedLanes,
    commands,
    announce: feedback.announce,
    blockedByLock,
  });
  const windows = useBoardWindows({
    board,
    commands,
    feedback,
    focus,
    blockedByLock,
  });
  useBoardShortcuts({
    onFocusSearch: () => searchRef.current?.focus(),
  });

  const { panel, archiveView } = windows;
  const shownCard = panel.visible ? panel.location?.card : undefined;
  useCardUrl({
    ready: loaded,
    board,
    boardId: params.boardId,
    openKey: shownCard
      ? cardKey({ card: shownCard, prefix: keyPrefix })
      : undefined,
    onOpen: panel.open,
    onOpenArchived: archiveView.showCard,
    onUnavailable: (text) => feedback.notify({ color: 'warning', text }),
  });

  return {
    board,
    shown,
    commands,
    storage,
    loadMore: state.loadMore,
    archivePages: state.archivePages,
    feedback,
    focus,
    filter,
    view,
    setView,
    listSort,
    collapsedLanes,
    blockedByLock,
    moves,
    windows,
    searchRef,
    instructionsId,
    isClient,
    today: isClient ? todayIso() : undefined,
  };
}
