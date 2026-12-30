'use client';

import { useScreenReady } from '@/shared/hooks/use-screen-ready';
import { BoardLoadState } from './board-load-state';
import { BoardNotices } from './board-notices';
import { BoardOverlays } from './board-overlays';
import { BoardReadingsProvider } from './board-readings-context';
import { BoardToolbarArea } from './board-toolbar-area';
import { BoardViews } from './board-views';
import { CardProcessScopeProvider } from './card-process-scope';
import type { BoardSettings } from './dialogs/board-settings-dialog';
import type { BoardState } from './use-board';
import type { BoardFeedback } from './use-board-feedback';
import { useBoardScreen } from './use-board-screen';

export interface KanbanBoardLayoutProps {
  /** O quadro, os comandos e a gravação, de quem guarda o quadro. */
  readonly state: BoardState;
  /** Os avisos da tela, os mesmos que recebem a recusa dos comandos. */
  readonly feedback: BoardFeedback;
  /** Chave do quadro no navegador, onde ficam as preferências de tela. */
  readonly storageKey?: string;
  /** Com ela, o quadro ganha a janela "Configurar quadro", com nome e prefixo do código. */
  readonly settings?: BoardSettings;
  /** Id do quadro, quando ele é um de vários: o card do endereço só vale se o endereço pedir este quadro. */
  readonly boardId?: string;
}

/**
 * A tela do quadro, seja quem for que o guarde: o aviso de carregando e o de erro com nova tentativa enquanto o quadro
 * não chega e, depois, o quadro em quatro áreas.
 *
 * NOTE: o estado da tela é montado em `useBoardScreen`; aqui fica só o layout.
 */
export function KanbanBoardLayout({
  state,
  feedback,
  storageKey,
  settings,
  boardId,
}: Readonly<KanbanBoardLayoutProps>) {
  const screen = useBoardScreen({ state, feedback, storageKey, boardId });
  const { storage } = screen;
  useScreenReady(storage.phase.kind !== 'ready');
  if (storage.phase.kind !== 'ready') {
    return (
      <div ref={screen.focus.rootRef} className="kanban-board">
        <BoardLoadState
          phase={storage.phase}
          loadingLabel="Carregando o quadro…"
          failedMessage="Não foi possível carregar o quadro."
          onRetry={storage.retryLoad}
        />
      </div>
    );
  }

  return (
    <div ref={screen.focus.rootRef} className="kanban-board">
      <BoardNotices
        save={storage.save}
        saveActions={storage.saveActions}
        notice={feedback.notice}
        onDismiss={feedback.dismissNotice}
      />
      <BoardToolbarArea screen={screen} hasSettings={settings !== undefined} />
      <CardProcessScopeProvider boardId={boardId}>
        <BoardReadingsProvider scope={state.readings ?? null}>
          <BoardViews screen={screen} boardId={boardId} />
          <BoardOverlays screen={screen} settings={settings} />
        </BoardReadingsProvider>
      </CardProcessScopeProvider>
      <div
        className="visually-hidden"
        role="status"
        aria-label="Avisos do quadro"
        aria-live="assertive"
        aria-atomic="true"
      >
        {feedback.announcement}
      </div>
    </div>
  );
}
