import type { Board } from '../model/board';
import type { BoardHolder } from './board-reads';
import { type BoardCommandSnapshot, SAVED } from './board-store';
import { previewIntent } from './intent-preview';
import type { IntentQueue } from './intent-queue';

/** O quadro confirmado pelo serviço e o que a tela vê dele: o confirmado com o efeito provável da fila. */
export interface ConfirmedBoard extends BoardHolder {
  readonly snapshot: () => BoardCommandSnapshot;
  /** Recalcula o que a tela vê e avisa quem acompanha. */
  readonly publish: () => void;
  readonly subscribe: (listener: () => void) => () => void;
}

interface PreviewedParams {
  readonly confirmed: Board | null;
  readonly queue: IntentQueue;
}

function previewed({ confirmed, queue }: PreviewedParams): Board | null {
  if (confirmed === null) {
    return null;
  }
  let board = confirmed;
  for (const entry of queue.entries()) {
    board = previewIntent({ board, intent: entry.intent });
  }
  return board;
}

export function createConfirmedBoard(queue: IntentQueue): ConfirmedBoard {
  const listeners = new Set<() => void>();
  let confirmed: Board | null = null;
  let snapshot: BoardCommandSnapshot = { board: null, status: SAVED };

  function publish() {
    snapshot = {
      board: previewed({ confirmed, queue }),
      status: queue.status(),
    };
    for (const listener of listeners) {
      listener();
    }
  }

  return {
    current: () => confirmed,
    replace(board) {
      confirmed = board;
      publish();
    },
    update(change) {
      if (confirmed !== null) {
        confirmed = change(confirmed);
      }
      publish();
    },
    snapshot: () => snapshot,
    publish,
    subscribe(listener) {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },
  };
}
