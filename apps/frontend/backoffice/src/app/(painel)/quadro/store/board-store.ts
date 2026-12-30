import type { ArchiveEntry, Board, BoardPerson } from '../model/board';
import type { CardComment, CardRelation } from '../model/card-extras';
import type { BoardIntent, IntentOutcome } from './board-intents';

/**
 * O que a leitura do quadro devolveu. Com `empty`, o serviço não tem o quadro: a tela segue com o que já tem. Com
 * `failed`, `message` é o motivo, em uma frase para a tela.
 */
export type BoardLoad =
  | { readonly kind: 'found'; readonly board: Board }
  | { readonly kind: 'empty' }
  | { readonly kind: 'failed'; readonly message: string };

/**
 * Situação dos comandos do quadro que está na tela. `pending` tem comando esperando ou em envio; `failed` parou por
 * falha passageira e espera a nova tentativa, marcada por `busy` enquanto anda.
 */
export type SaveStatus =
  | { readonly kind: 'saved' }
  | { readonly kind: 'pending' }
  | {
      readonly kind: 'failed';
      readonly message: string;
      readonly busy: boolean;
    };

export const SAVED: SaveStatus = { kind: 'saved' };

/** O que a tela lê do quadro que vive no serviço `board`: o quadro (depois de lido) e a situação dos comandos. */
export interface BoardCommandSnapshot {
  /** O quadro confirmado pelo serviço, com as intenções ainda em envio já aplicadas; `null` antes da leitura. */
  readonly board: Board | null;
  /** `pending` com comando em envio; `failed` quando um comando parou por falha passageira e espera `retry`. */
  readonly status: SaveStatus;
}

/** O que a tela leu à parte, ou o motivo da falha, em uma frase para a tela. */
export type Reading<T> =
  | { readonly ok: true; readonly value: T }
  | { readonly ok: false; readonly message: string };

/** Uma página do que a tela lê aos poucos; `nextCursor` é `null` na última. */
export interface ReadPage<T> {
  readonly items: readonly T[];
  readonly nextCursor: string | null;
}

export interface CardPageRequest {
  readonly cardId: string;
  /** Cursor da página seguinte; sem ele, a primeira. */
  readonly cursor?: string;
}

export interface AttachmentRequest {
  readonly cardId: string;
  readonly attachmentId: string;
}

/** A outra ponta de uma relação, como está agora, inclusive se foi arquivada. */
export interface CardRelationView extends CardRelation {
  readonly archived: boolean;
}

/** Anexo do card: um arquivo, baixado por `download`, ou um link. */
export interface CardAttachmentView {
  readonly id: string;
  readonly name: string;
  readonly kind: 'file' | 'link';
  /** Endereço do link; o arquivo não tem. */
  readonly url?: string;
  /** Tamanho do arquivo, em bytes; o link não tem. */
  readonly size?: number;
  /** Data e hora, ISO 8601. */
  readonly at: string;
  /** Nome de quem anexou. */
  readonly addedBy: string;
}

/** O arquivo baixado e o nome com que ele é salvo. */
export interface DownloadedFile {
  readonly blob: Blob;
  readonly fileName: string;
}

/** Um registro do histórico do card em uma frase, com quem agiu. */
export interface ActivityLine {
  readonly id: string;
  /** Data e hora, ISO 8601. */
  readonly at: string;
  readonly text: string;
  /** Nome de quem agiu, ou "Regra do quadro" quando foi uma regra. */
  readonly actor: string;
  readonly byRule: boolean;
  /** Nome da automação que fez o efeito; ausente quando foi uma pessoa. */
  readonly automation?: string;
}

/**
 * O que o quadro do serviço `board` lê à parte, quando a tela pede: o arquivo do quadro, as relações, os comentários,
 * os anexos e o histórico de um card, e as pessoas do espaço, que podem ser responsáveis.
 */
export interface BoardReadings {
  /** Os cards arquivados, do mais recente ao mais antigo; cada entrada é o card escolhido no arquivamento. */
  readonly archive: (
    cursor?: string,
  ) => Promise<Reading<ReadPage<ArchiveEntry>>>;
  readonly relations: (
    cardId: string,
  ) => Promise<Reading<readonly CardRelationView[]>>;
  /** Do mais antigo ao mais recente, com o nome de quem escreveu. */
  readonly comments: (
    request: CardPageRequest,
  ) => Promise<Reading<ReadPage<CardComment>>>;
  readonly attachments: (
    cardId: string,
  ) => Promise<Reading<readonly CardAttachmentView[]>>;
  readonly download: (
    request: AttachmentRequest,
  ) => Promise<Reading<DownloadedFile>>;
  /** Do registro mais recente ao mais antigo. */
  readonly activity: (
    request: CardPageRequest,
  ) => Promise<Reading<ReadPage<ActivityLine>>>;
  /** As pessoas do espaço, lidas uma vez por quadro aberto (de novo depois de uma falha). */
  readonly people: () => Promise<Reading<readonly BoardPerson[]>>;
}

/**
 * Porta do quadro que vive no serviço `board`: cada ação é uma intenção enviada como comando, na ordem em que foi
 * pedida, e os cards são lidos por coluna, uma página por vez. O que muda chega por `subscribe` e `snapshot`; o que a
 * tela lê à parte, por `readings`.
 */
export interface BoardCommandStore {
  /** Lê o quadro e a primeira página de cada coluna; a falha de uma coluna fica na `page` dela. */
  readonly load: () => Promise<BoardLoad>;
  readonly snapshot: () => BoardCommandSnapshot;
  readonly subscribe: (listener: () => void) => () => void;
  /**
   * Envia a intenção depois das que já esperam a vez. Resolve quando o serviço aceita ou recusa; a falha passageira
   * (rede, tempo esgotado, servidor) para a fila até `retry`, que repete a mesma chave.
   */
  readonly send: (intent: BoardIntent) => Promise<IntentOutcome>;
  /** Lê a página seguinte dos cards da coluna, ou de novo a primeira, depois de uma falha. */
  readonly loadMore: (columnId: string) => Promise<void>;
  /** Relê um card que o serviço mudou sem a tela pedir (a reserva da execução, quando ela começa ou termina). */
  readonly rereadCard: (cardId: string) => Promise<void>;
  /** A última revisão lida do recurso (`board:<id>`, `column:<id>`, `card:<id>`); `undefined` se ainda não foi lido. */
  readonly revisionOf: (key: string) => number | undefined;
  readonly retry: () => void;
  /** Relê o quadro quando nada espera para ser enviado; `null` quando há envio pendente ou a leitura falha. */
  readonly refresh: () => Promise<Board | null>;
  /** Termina quando não há mais comando esperando a vez, tenha ele dado certo ou não. */
  readonly flush: () => Promise<void>;
  /** Abandona os pedidos que ainda não saíram e espera o que está sendo enviado. */
  readonly discardUnsent: () => Promise<void>;
  readonly readings: BoardReadings;
}
