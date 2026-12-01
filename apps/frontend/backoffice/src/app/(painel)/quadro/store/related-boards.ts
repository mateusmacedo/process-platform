import type { BoardsApi } from '@/shared/api/boards-api';
import { boardStorageKey } from '@/shared/board/storage-keys';
import { readStorage, writeStorage } from '../browser-storage';
import type { Board, CardRelation } from '../model/board';
import { boardOfDocument, toBoardDocument } from '../model/board-document';
import {
  type MirrorMode,
  mirrorRelation,
  type RelatedCard,
  relatedCardsOf,
} from '../model/relation-mirror';
import { parseStoredBoard, serializeBoard } from '../model/storage';

export type RelatedCardsRead =
  | { readonly ok: true; readonly cards: readonly RelatedCard[] }
  | { readonly ok: false; readonly message: string };

export type MirrorResult =
  | { readonly ok: true }
  | { readonly ok: false; readonly message: string };

export interface MirrorRequest {
  readonly boardId: string;
  readonly cardId: string;
  /** A relação vista do card de destino: aponta o card de onde ela foi feita. */
  readonly relation: CardRelation;
  readonly mode: MirrorMode;
  readonly at: string;
}

/** Os outros quadros, de onde saem os cards que podem ser relacionados e onde fica a outra ponta de cada relação. */
export interface RelatedBoards {
  readonly cards: (boardId: string) => Promise<RelatedCardsRead>;
  /** Grava a outra ponta da relação; o card que já não existe só impede acrescentar, não tirar. */
  readonly mirror: (request: MirrorRequest) => Promise<MirrorResult>;
}

export const UNREADABLE_RELATED =
  'Não foi possível ler o outro quadro. Tente de novo.';
export const MISSING_RELATED =
  'O card escolhido não está mais no outro quadro.';
const NOT_SAVED = 'Não foi possível gravar a relação no navegador.';
const BUSY_RELATED =
  'O outro quadro mudou várias vezes seguidas. Tente de novo em instantes.';

/** Quantas vezes a gravação no outro quadro é tentada quando alguém o gravou no meio. */
const MIRROR_ATTEMPTS = 3;

interface ApplyMirrorParams {
  readonly board: Board;
  readonly request: MirrorRequest;
}

/** O quadro de destino com a relação aplicada, `null` quando nada muda, ou a recusa. */
type MirrorPlan =
  | { readonly kind: 'write'; readonly board: Board }
  | { readonly kind: 'skip' }
  | { readonly kind: 'refuse'; readonly message: string };

function planMirror({ board, request }: ApplyMirrorParams): MirrorPlan {
  const { cardId, relation, mode, at } = request;
  const outcome = mirrorRelation({ board, cardId, relation, mode, at });
  if (outcome.kind === 'changed') {
    return { kind: 'write', board: outcome.board };
  }
  if (outcome.kind === 'missing' && mode === 'add') {
    return { kind: 'refuse', message: MISSING_RELATED };
  }
  return { kind: 'skip' };
}

const MIRRORED: MirrorResult = { ok: true };

function refusal(message: string): MirrorResult {
  return { ok: false, message };
}

/** Uma tentativa de gravar no outro quadro: terminou, com o resultado, ou esbarrou na gravação de outra pessoa. */
type MirrorStep =
  | { readonly done: true; readonly result: MirrorResult }
  | { readonly done: false };

function finished(result: MirrorResult): MirrorStep {
  return { done: true, result };
}

/** Os outros quadros gravados neste navegador, cada um na chave dele. */
export function createBrowserRelatedBoards(): RelatedBoards {
  return {
    async cards(boardId) {
      const board = parseStoredBoard(readStorage(boardStorageKey(boardId)));
      if (board === null) {
        return { ok: false, message: UNREADABLE_RELATED };
      }
      return { ok: true, cards: relatedCardsOf(board) };
    },
    async mirror(request) {
      const key = boardStorageKey(request.boardId);
      const board = parseStoredBoard(readStorage(key));
      if (board === null) {
        return request.mode === 'remove'
          ? MIRRORED
          : refusal(UNREADABLE_RELATED);
      }
      const plan = planMirror({ board, request });
      if (plan.kind === 'refuse') {
        return refusal(plan.message);
      }
      if (plan.kind === 'skip') {
        return MIRRORED;
      }
      const saved = writeStorage({ key, value: serializeBoard(plan.board) });
      return saved ? MIRRORED : refusal(NOT_SAVED);
    },
  };
}

/** Os outros quadros gravados na API, cada um como documento inteiro, com a revisão lida. */
export function createHttpRelatedBoards(api: BoardsApi): RelatedBoards {
  async function mirrorOnce(request: MirrorRequest): Promise<MirrorStep> {
    const read = await api.get(request.boardId);
    if (!read.ok) {
      const gone = read.error.kind === 'not-found' && request.mode === 'remove';
      return finished(gone ? MIRRORED : refusal(read.error.message));
    }
    const board = boardOfDocument(read.value);
    if (board === null) {
      return finished(refusal(UNREADABLE_RELATED));
    }
    const plan = planMirror({ board, request });
    if (plan.kind === 'refuse') {
      return finished(refusal(plan.message));
    }
    if (plan.kind === 'skip') {
      return finished(MIRRORED);
    }
    const { id, name, revision } = read.value;
    const written = await api.update({
      ...toBoardDocument({ id, name, board: plan.board }),
      revision,
    });
    if (written.ok) {
      return finished(MIRRORED);
    }
    if (written.error.kind === 'conflict') {
      return { done: false };
    }
    return finished(refusal(written.error.message));
  }

  return {
    async cards(boardId) {
      const read = await api.get(boardId);
      if (!read.ok) {
        return { ok: false, message: read.error.message };
      }
      const board = boardOfDocument(read.value);
      if (board === null) {
        return { ok: false, message: UNREADABLE_RELATED };
      }
      return { ok: true, cards: relatedCardsOf(board) };
    },
    async mirror(request) {
      // WHY: outra pessoa pode gravar o quadro de destino entre a leitura e a gravação; a revisão recusada faz ler de
      // novo e reaplicar, o que é seguro porque a relação repetida não muda nada.
      for (let attempt = 1; attempt <= MIRROR_ATTEMPTS; attempt += 1) {
        const step = await mirrorOnce(request);
        if (step.done) {
          return step.result;
        }
      }
      return { ok: false, message: BUSY_RELATED };
    },
  };
}
