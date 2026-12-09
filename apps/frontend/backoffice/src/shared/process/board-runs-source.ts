import { type BoardRun, boardRunsOf, sortRuns } from './board-runs';

/** As execuções em andamento que a leitura achou. */
export interface LoadedBoardRuns {
  readonly kind: 'loaded';
  /** As atrasadas primeiro; depois, as iniciadas há mais tempo. */
  readonly runs: readonly BoardRun[];
  /** Nomes dos quadros que não deu para ler: com algum, a lista pode estar incompleta. */
  readonly unreadBoards: readonly string[];
}

/** O que a leitura de todos os quadros devolve: o que ela achou, no formato `L`, ou a falha da leitura inteira. */
export type BoardsReading<L> =
  | L
  /** A leitura inteira falhou (rede, servidor, nenhum espaço ativo), com o motivo no texto pronto para a tela. */
  | { readonly kind: 'failed'; readonly message: string };

/** Por onde uma lista lê os quadros: o serviço `board`, pela API do painel, ou a falha de quem não pode lê-los. */
export interface BoardsSource<L> {
  /** Lê todos os quadros; `at` é o instante da leitura (ISO 8601). */
  readonly load: (at: string) => Promise<BoardsReading<L>>;
}

export type BoardRunsReading = BoardsReading<LoadedBoardRuns>;

/** Por onde a lista de execuções lê os quadros. */
export type BoardRunsSource = BoardsSource<LoadedBoardRuns>;

/** O que a leitura conseguiu de um quadro. */
export type BoardContent =
  | { readonly kind: 'read'; readonly board: unknown }
  /** O quadro existe, mas não deu para ler o conteúdo dele. */
  | { readonly kind: 'unread' }
  /** O quadro saiu do servidor depois de a lista ser lida. */
  | { readonly kind: 'absent' };

export interface BoardEntry {
  readonly id: string;
  readonly name: string;
  readonly content: BoardContent;
}

export interface CollectRunsParams {
  readonly entries: readonly BoardEntry[];
  /** Instante da leitura (ISO 8601), para dizer o que está atrasado. */
  readonly at: string;
}

/** Como juntar os quadros lidos no que uma lista mostra. */
export type CollectBoards<L> = (params: CollectRunsParams) => L;

/** Junta as execuções em andamento dos quadros lidos, na ordem da lista, e os nomes dos que não deu para ler. */
export function collectRuns(params: CollectRunsParams): LoadedBoardRuns {
  const { entries, at } = params;
  const runs: BoardRun[] = [];
  const unreadBoards: string[] = [];
  for (const entry of entries) {
    const { content } = entry;
    if (content.kind === 'unread') {
      unreadBoards.push(entry.name);
    }
    if (content.kind === 'read') {
      const found = boardRunsOf({
        boardId: entry.id,
        boardName: entry.name,
        board: content.board,
        at,
      });
      runs.push(...found);
    }
  }
  return { kind: 'loaded', runs: sortRuns(runs), unreadBoards };
}
