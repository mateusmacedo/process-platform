'use client';

import { RealtimeNote } from '@/shared/ui/realtime-note';
import type { BoardSettings } from './dialogs/board-settings-dialog';

import { KanbanBoardLayout } from './kanban-board-layout';
import type { BoardCommandStore } from './store/board-store';
import { useBoard } from './use-board';
import { useBoardFeedback } from './use-board-feedback';
import { useBoardRealtime } from './use-board-realtime';

export interface ServiceKanbanBoardProps {
  /** O quadro no serviço `board`. */
  readonly store: BoardCommandStore;
  /** Chave do quadro no navegador, onde ficam as preferências de tela. */
  readonly storageKey: string;
  /** Com ela, o quadro ganha a janela "Configurar quadro", com nome e prefixo do código. */
  readonly settings?: BoardSettings;
  readonly boardId: string;
}

/**
 * Quadro kanban que vive no serviço `board`: cada ação vira um comando, os cards chegam por coluna, uma página por vez,
 * e a recusa do serviço aparece no aviso do quadro com o texto do `code`.
 */
export function ServiceKanbanBoard({
  store,
  storageKey,
  settings,
  boardId,
}: Readonly<ServiceKanbanBoardProps>) {
  const feedback = useBoardFeedback();
  const state = useBoard({ store, onRefused: feedback.warn });
  const realtime = useBoardRealtime({
    store,
    boardId,
    saving: state.storage.save.kind !== 'saved',
  });
  return (
    <>
      <RealtimeNote status={realtime} />
      <KanbanBoardLayout
        state={state}
        feedback={feedback}
        storageKey={storageKey}
        settings={settings}
        boardId={boardId}
      />
    </>
  );
}
