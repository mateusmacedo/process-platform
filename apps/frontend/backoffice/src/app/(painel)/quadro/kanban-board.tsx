'use client';

import type { BoardSettings } from './dialogs/board-settings-dialog';
import { KanbanBoardLayout } from './kanban-board-layout';
import type { BoardLabel, BoardLane } from './model/board';
import type { BoardStore } from './store/board-store';
import { useBoardFeedback } from './use-board-feedback';
import { useDocumentBoard } from './use-document-board';

export interface KanbanBoardProps {
  readonly initialLanes: readonly BoardLane[];
  readonly initialLabels?: readonly BoardLabel[];
  /** Chave do quadro no navegador: guarda as preferências de tela e, sem `store`, o próprio quadro. */
  readonly storageKey?: string;
  /** Onde o quadro é lido e gravado, quando não é na chave do navegador. */
  readonly store?: BoardStore;
  /** Com ela, o quadro ganha a janela "Configurar quadro", com nome e prefixo do código. */
  readonly settings?: BoardSettings;
  /** Nome de quem comenta nos cards e age nos processos. */
  readonly author?: string;
  /** Id do quadro, quando ele é um de vários: o card do endereço só vale se o endereço pedir este quadro. */
  readonly boardId?: string;
}

/**
 * Quadro kanban guardado inteiro, como documento: colunas e cards criados, movidos (arrastando ou pelo teclado) e
 * editados, com busca, filtro por etiqueta, arquivo, painel de detalhes com hierarquia e histórico, e o card aberto no
 * endereço da página. Com `storageKey`, o quadro fica gravado no navegador; com `store`, onde ele disser; sem os dois,
 * só na memória.
 */
export function KanbanBoard({
  initialLanes,
  initialLabels,
  storageKey,
  store,
  settings,
  author = 'Você',
  boardId,
}: Readonly<KanbanBoardProps>) {
  const feedback = useBoardFeedback();
  const state = useDocumentBoard({
    initialLanes,
    initialLabels,
    storageKey,
    store,
    author,
    onRefused: feedback.warn,
  });
  return (
    <KanbanBoardLayout
      state={state}
      feedback={feedback}
      storageKey={storageKey}
      settings={settings}
      author={author}
      boardId={boardId}
    />
  );
}
