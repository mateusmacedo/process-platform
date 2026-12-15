import { useEffect, useRef } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import type { RealtimeStatus } from '@/shared/api/realtime-channel';
import { useRealtime } from '@/shared/hooks/use-realtime';

import type { BoardCommandStore } from './store/board-store';

export interface UseBoardRealtimeParams {
  readonly store: BoardCommandStore;
  readonly boardId: string;
  /** Há alteração da tela ainda não gravada: a releitura espera. */
  readonly saving: boolean;
}

/**
 * Relê o quadro quando o servidor avisa que ele mudou. Com gravação pendente, a releitura fica guardada e roda quando a
 * gravação termina, para não passar por cima do que a pessoa acabou de fazer.
 */
export function useBoardRealtime(
  params: UseBoardRealtimeParams,
): RealtimeStatus {
  const { store, boardId, saving } = params;
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  const stale = useRef(false);

  const refresh = () => {
    if (saving) {
      stale.current = true;
      return;
    }
    void store.refresh().then((board) => {
      stale.current = board === null;
    });
  };

  useEffect(() => {
    if (!saving && stale.current) {
      stale.current = false;
      void store.refresh();
    }
  }, [saving, store]);

  return useRealtime({
    workspaceId,
    resources: [`board:${boardId}`],
    knownRevision: store.revisionOf,
    onChange: refresh,
    onResync: refresh,
  });
}
