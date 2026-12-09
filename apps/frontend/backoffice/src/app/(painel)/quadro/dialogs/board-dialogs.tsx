import type { BoardLane } from '../model/board';
import {
  LaneLimitDialog,
  type LaneRemoval,
  RemoveLaneDialog,
} from './lane-dialogs';
import { OnClosed } from './on-closed';

export type BoardDialogRequest =
  | { readonly kind: 'limit'; readonly lane: BoardLane }
  | { readonly kind: 'remove-lane'; readonly lane: BoardLane };

/** Janela aberta, ou fechando: o pedido continua guardado até o fim da animação de saída. */
export interface BoardDialog {
  /** Muda a cada abertura, para o conteúdo da janela começar do zero. */
  readonly key: number;
  readonly open: boolean;
  readonly request: BoardDialogRequest;
  /** Coluna cujo título recebe o foco quando a janela termina de fechar. */
  readonly focusLaneId?: string;
}

export interface LaneLimitChange {
  readonly laneId: string;
  readonly limit: number | undefined;
  readonly strict: boolean;
}

export interface BoardDialogHandlers {
  readonly onSaveLimit: (change: LaneLimitChange) => void;
  readonly onRemoveLane: (change: LaneRemoval) => void;
  readonly onCancel: () => void;
  /** A janela terminou de fechar. */
  readonly onClosed: (focusLaneId: string | undefined) => void;
}

export interface BoardDialogsProps {
  readonly dialog: BoardDialog | null;
  readonly lanes: readonly BoardLane[];
  readonly handlers: BoardDialogHandlers;
}

/**
 * As janelas de confirmação do quadro; só uma fica aberta por vez.
 *
 * NOTE: o conteúdo da janela também desmonta uma vez ao abrir, quando vai para o portal; só vale o fim do fechamento.
 */
export function BoardDialogs({
  dialog,
  lanes,
  handlers,
}: Readonly<BoardDialogsProps>) {
  if (!dialog) {
    return null;
  }
  const { key, open, request } = dialog;
  const closed = (
    <OnClosed
      onClosed={() => {
        if (!open) {
          handlers.onClosed(dialog.focusLaneId);
        }
      }}
    />
  );
  switch (request.kind) {
    case 'limit':
      return (
        <LaneLimitDialog
          key={key}
          visible={open}
          lane={request.lane}
          onSave={({ limit, strict }) =>
            handlers.onSaveLimit({ laneId: request.lane.id, limit, strict })
          }
          onCancel={handlers.onCancel}
        >
          {closed}
        </LaneLimitDialog>
      );
    case 'remove-lane':
      return (
        <RemoveLaneDialog
          key={key}
          visible={open}
          lane={request.lane}
          lanes={lanes}
          onConfirm={handlers.onRemoveLane}
          onCancel={handlers.onCancel}
        >
          {closed}
        </RemoveLaneDialog>
      );
  }
}
