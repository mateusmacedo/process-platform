import { useEffect, useMemo, useState, useSyncExternalStore } from 'react';

import { useSwitchGuard } from '@/core/session/switch-guards';
import { useReloadOnFocus } from '@/shared/hooks/use-reload-on-focus';

import type { BoardCommands } from './board-commands';
import type { BoardReadingsScope } from './board-readings-context';
import type { BoardStorage } from './board-storage';
import type { ArchiveEntry, Board } from './model/board';
import { createBoard } from './model/board-state';
import { serviceBoardCommands } from './service-board-commands';
import type { BoardCommandStore, SaveStatus } from './store/board-store';
import {
  failedPhase,
  LOADING,
  type LoadPhase,
  READY,
} from './store/load-phase';
import type { PagedReading } from './use-read-pages';
import { useServiceReadings } from './use-service-readings';
import { useUnsavedWarning } from './use-unsaved-warning';

/** O que a tela do quadro recebe de quem guarda o quadro. */
export interface BoardState {
  readonly board: Board;
  /** O quadro gravado já foi lido (ou não há o que ler). */
  readonly loaded: boolean;
  /** A leitura e a gravação do quadro, com as saídas de cada falha. */
  readonly storage: BoardStorage;
  readonly commands: BoardCommands;
  /** Só no quadro do serviço `board`: lê a página seguinte dos cards da coluna, ou de novo a primeira, depois da falha. */
  readonly loadMore?: (laneId: string) => void;
  /** Só no quadro do serviço `board`: o que a tela lê à parte e quantas vezes cada leitura ficou velha. */
  readonly readings?: BoardReadingsScope;
  /** Só no quadro do serviço `board`: o arquivo, lido aos poucos, que também está em `board.archive`. */
  readonly archivePages?: PagedReading<ArchiveEntry>;
}

export interface UseBoardParams {
  /** O quadro no serviço `board`, aberto no workspace ativo. */
  readonly store: BoardCommandStore;
  /** O serviço recusou um pedido; o texto vem do `code` da recusa. */
  readonly onRefused?: (text: string) => void;
}

/** A leitura de um quadro; trocar de quadro recomeça a leitura. */
interface Reading {
  readonly store: BoardCommandStore;
  readonly phase: LoadPhase;
}

/** O quadro antes da primeira leitura, que a tela não mostra: ela mostra o aviso de carregando. */
const UNREAD_BOARD = createBoard({ lanes: [] });

/**
 * O quadro que vive no serviço `board`: lê o quadro e a primeira página de cada coluna ao montar, relê ao voltar para a
 * aba, e cada pedido da tela vira uma intenção, enviada na ordem em que foi feita, sem desfazer. O arquivo do quadro
 * vem do serviço aos poucos e é relido depois de arquivar ou restaurar.
 */
export function useBoard(params: UseBoardParams): BoardState {
  const { store, onRefused } = params;
  const snapshot = useSyncExternalStore(
    store.subscribe,
    store.snapshot,
    store.snapshot,
  );
  const [reading, setReading] = useState<Reading>({ store, phase: LOADING });
  const [archiveLaneHidden, setArchiveLaneHidden] = useState(false);
  const { tracked, readings, archivePages } = useServiceReadings(store);
  const phase = reading.store === store ? reading.phase : LOADING;
  const loaded = phase.kind === 'ready';
  const loading = phase.kind === 'loading';
  const status: SaveStatus = snapshot.status;

  useEffect(() => {
    if (!loading) {
      return;
    }
    let current = true;
    void store.load().then((result) => {
      if (!current) {
        return;
      }
      const next =
        result.kind === 'failed' ? failedPhase(result.message) : READY;
      setReading({ store, phase: next });
    });
    return () => {
      current = false;
    };
  }, [store, loading]);

  useUnsavedWarning(status.kind !== 'saved');
  useSwitchGuard({
    hasChanges: status.kind !== 'saved',
    discard: () => store.discardUnsent(),
  });
  useReloadOnFocus({
    enabled: loaded && status.kind === 'saved',
    reload: () => {
      void store.refresh();
    },
  });

  const read = snapshot.board ?? UNREAD_BOARD;
  const archive = archivePages.items;
  const board = useMemo<Board>(
    () => ({
      ...read,
      archive,
      config: { ...read.config, archiveLaneHidden },
    }),
    [read, archive, archiveLaneHidden],
  );
  const commands = serviceBoardCommands({
    store: tracked,
    board,
    refuse: (text) => onRefused?.(text),
    setArchiveLaneHidden,
    rereadCard: store.rereadCard,
  });

  return {
    board,
    loaded,
    storage: {
      loaded,
      phase,
      retryLoad: () => setReading({ store, phase: LOADING }),
      save: status,
      saveActions: { retry: store.retry },
      flush: () => store.flush().then(() => store.snapshot().status),
    },
    commands,
    loadMore: (laneId) => {
      void store.loadMore(laneId);
    },
    readings,
    archivePages,
  };
}
