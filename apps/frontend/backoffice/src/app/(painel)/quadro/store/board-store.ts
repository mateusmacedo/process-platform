import type {
  ArchiveEntry,
  Board,
  BoardPerson,
  CardComment,
  CardRelation,
} from '../model/board';
import type { BoardIntent, IntentOutcome } from './board-intents';

/**
 * O que a leitura do quadro devolveu. Com `empty` não há quadro gravado que dê para ler: a tela segue com o quadro
 * que já tem, e ele passa a ser o gravado. Com `failed`, `message` é o motivo, em uma frase para a tela.
 */
export type BoardLoad =
  | { readonly kind: 'found'; readonly board: Board }
  | { readonly kind: 'empty' }
  | { readonly kind: 'failed'; readonly message: string };

/**
 * Situação da gravação do quadro que está na tela. `pending` tem mudança esperando ou sendo gravada; `conflict` é o
 * quadro que mudou em outro lugar depois de lido. `busy` marca a nova tentativa, ou a saída do conflito, em andamento.
 */
export type SaveStatus =
  | { readonly kind: 'saved' }
  | { readonly kind: 'pending' }
  | {
      readonly kind: 'failed';
      readonly message: string;
      readonly busy: boolean;
    }
  | {
      readonly kind: 'conflict';
      readonly busy: boolean;
      /** Motivo pelo qual a última saída escolhida não deu certo. */
      readonly failure?: string;
    };

export const SAVED: SaveStatus = { kind: 'saved' };

/** O que só existe quando o quadro é gravado num servidor, com espera, falha e outra pessoa gravando ao mesmo tempo. */
export interface RemoteBoardActions {
  /**
   * Relê o quadro quando a pessoa volta para a aba. Devolve o quadro só quando o servidor tem uma versão mais nova e
   * a tela não tem mudança por gravar; `null` em todo outro caso, inclusive quando a leitura falha.
   */
  readonly refresh: () => Promise<Board | null>;
  readonly retry: () => void;
  /** Saída do conflito: grava a versão da tela por cima da que está no servidor. */
  readonly keepMine: () => void;
  /** Saída do conflito: descarta a versão da tela e devolve a do servidor; `null` quando a leitura falha. */
  readonly takeTheirs: () => Promise<Board | null>;
  /**
   * Envia agora o que espera para ser gravado e termina quando não há mais envio pendente, tenha ele dado certo ou
   * não: o desfecho está em `status`. É o que a tela chama ao sair e antes de abrir o que lê o quadro do servidor.
   */
  readonly flush: () => Promise<void>;
}

/**
 * Porta do conteúdo de um quadro: onde ele é lido e gravado. A leitura é sempre assíncrona; a gravação não bloqueia
 * a tela, e o desfecho dela chega por `status` e `subscribe`.
 */
export interface BoardStore {
  readonly load: () => Promise<BoardLoad>;
  /** O quadro que a própria porta entregou (por `load`, `watch` ou `remote`) não é gravado de volta. */
  readonly save: (board: Board) => void;
  readonly status: () => SaveStatus;
  readonly subscribe: (listener: () => void) => () => void;
  /** Avisa quando outra aba grava o quadro; só o armazenamento que avisa tem. */
  readonly watch?: (onChange: (board: Board) => void) => () => void;
  /** Sem ele, o quadro fica no navegador: a leitura não espera nem falha. */
  readonly remote?: RemoteBoardActions;
}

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
  readonly retry: () => void;
  /** Relê o quadro quando nada espera para ser enviado; `null` quando há envio pendente ou a leitura falha. */
  readonly refresh: () => Promise<Board | null>;
  /** Termina quando não há mais comando esperando a vez, tenha ele dado certo ou não. */
  readonly flush: () => Promise<void>;
  readonly readings: BoardReadings;
}
