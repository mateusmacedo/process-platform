import {
  type ApiError,
  type ApiResult,
  succeeded,
} from '@/shared/api/api-result';
import type { BoardApi } from '@/shared/api/board-api';
import type {
  BoardDetails,
  BoardSummary,
  Page,
} from '@/shared/api/board-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import type { CardApi } from '@/shared/api/card-api';

import {
  type BoardEntry,
  type BoardRunsSource,
  type BoardsSource,
  type CollectBoards,
  collectRuns,
  type LoadedBoardRuns,
} from './board-runs-source';
import {
  type ServiceColumnCards,
  serviceBoardContent,
  type WorkspaceMemberName,
} from './board-service-content';

/** Quantos quadros são lidos ao mesmo tempo: o bastante para não esperar um por um, sem pedir todos de uma vez. */
export const BOARD_READ_LIMIT = 4;

/**
 * Páginas lidas no máximo de cada lista (a dos quadros e a dos cards de cada coluna). WHY: o teto evita percorrer sem
 * fim uma lista que o serviço continue paginando por engano, como na lista de quadros da tela do quadro.
 */
export const MAX_PAGES = 20;

export interface WorkspaceMembers {
  readonly members: readonly WorkspaceMemberName[];
}

/** Os membros do espaço de trabalho, lidos do `access`, para o nome do responsável de cada card. */
export interface WorkspaceMembersApi {
  readonly workspace: (
    workspaceId: string,
  ) => Promise<ApiResult<WorkspaceMembers>>;
}

/** O que a leitura de todos os quadros usa: a lista e o quadro no serviço `board`, os cards e os membros do espaço. */
export interface BoardsReadingApi {
  readonly board: Pick<BoardApi, 'listBoards' | 'viewBoard'>;
  readonly cards: Pick<CardApi, 'listCards'>;
  readonly people: WorkspaceMembersApi;
}

interface InTurnsParams<T, R> {
  readonly items: readonly T[];
  /** Quantos rodam ao mesmo tempo. */
  readonly limit: number;
  readonly run: (item: T) => Promise<R>;
}

/** Roda `run` para cada item, no máximo `limit` de cada vez, e devolve os resultados na ordem dos itens. */
async function inTurns<T, R>(params: InTurnsParams<T, R>): Promise<R[]> {
  const { items, limit, run } = params;
  const results = new Array<R>(items.length);
  let next = 0;
  const worker = async (): Promise<void> => {
    while (next < items.length) {
      const index = next;
      next += 1;
      results[index] = await run(items[index]);
    }
  };
  const workers: Promise<void>[] = [];
  const count = Math.min(limit, items.length);
  for (let started = 0; started < count; started += 1) {
    workers.push(worker());
  }
  await Promise.all(workers);
  return results;
}

/** Lê a página do `cursor`; sem cursor, a primeira. */
type PageReader<T> = (
  cursor: string | undefined,
) => Promise<ApiResult<Page<T>>>;

/** Todos os itens de uma lista paginada, página por página, até a última ou até `MAX_PAGES`. */
async function readAllPages<T>(
  readPage: PageReader<T>,
): Promise<ApiResult<readonly T[]>> {
  const items: T[] = [];
  let cursor: string | undefined;
  for (let page = 0; page < MAX_PAGES; page += 1) {
    const result = await readPage(cursor);
    if (!result.ok) {
      return result;
    }
    items.push(...result.value.items);
    if (result.value.nextCursor === null) {
      break;
    }
    cursor = result.value.nextCursor;
  }
  return succeeded(items);
}

interface InWorkspaceParams {
  readonly api: BoardsReadingApi;
  readonly workspaceId: string;
}

/** WHY: sem os membros, a lista continua útil; os cards só ficam sem o nome do responsável. */
async function readMembers(
  params: InWorkspaceParams,
): Promise<readonly WorkspaceMemberName[]> {
  const { api, workspaceId } = params;
  const result = await api.people.workspace(workspaceId);
  return result.ok ? result.value.members : [];
}

interface ReadColumnsParams extends InWorkspaceParams {
  readonly details: BoardDetails;
}

/**
 * Os cards de cada coluna do quadro, todas as páginas, uma coluna depois da outra. A coluna que responde 404 saiu do
 * quadro depois de ele ser lido e fica de fora; outra falha é a do quadro inteiro.
 */
async function readColumns(
  params: ReadColumnsParams,
): Promise<ApiResult<readonly ServiceColumnCards[]>> {
  const { api, workspaceId, details } = params;
  const columns: ServiceColumnCards[] = [];
  for (const column of details.columns) {
    const cards = await readAllPages((cursor) =>
      api.cards.listCards({
        workspaceId,
        boardId: details.id,
        columnId: column.id,
        cursor,
      }),
    );
    if (cards.ok) {
      columns.push({ columnId: column.id, cards: cards.value });
    } else if (cards.error.kind !== 'not-found') {
      return cards;
    }
  }
  return succeeded(columns);
}

interface BoardRead {
  readonly entry: BoardEntry;
  /** Por que o quadro não foi lido, no texto pronto para a tela; só na leitura que falhou. */
  readonly failure?: string;
}

interface FailedReadParams {
  readonly id: string;
  readonly name: string;
  readonly error: ApiError;
}

/** O quadro que saiu do servidor depois de a lista ser lida não é falha; outro erro deixa o quadro sem leitura. */
function failedRead(params: FailedReadParams): BoardRead {
  const { id, name, error } = params;
  if (error.kind === 'not-found') {
    return { entry: { id, name, content: { kind: 'absent' } } };
  }
  return {
    entry: { id, name, content: { kind: 'unread' } },
    failure: boardErrorMessage(error),
  };
}

interface ReadBoardParams extends InWorkspaceParams {
  readonly summary: BoardSummary;
  readonly people: readonly WorkspaceMemberName[];
}

/** O quadro aberto e os cards das colunas dele, no formato do conteúdo que o quadro gravava, com o nome atual. */
async function readBoard(params: ReadBoardParams): Promise<BoardRead> {
  const { api, workspaceId, summary, people } = params;
  const { id } = summary;
  const details = await api.board.viewBoard({ workspaceId, boardId: id });
  if (!details.ok) {
    return failedRead({ id, name: summary.name, error: details.error });
  }
  const { name } = details.value;
  const columns = await readColumns({
    api,
    workspaceId,
    details: details.value,
  });
  if (!columns.ok) {
    return failedRead({ id, name, error: columns.error });
  }
  const board = serviceBoardContent({
    summary: details.value,
    columns: columns.value,
    people,
  });
  return { entry: { id, name, content: { kind: 'read', board } } };
}

export interface HttpBoardsSourceParams<L> {
  readonly api: BoardsReadingApi;
  /** Workspace ativo, onde os quadros moram. */
  readonly workspaceId: string;
  readonly collect: CollectBoards<L>;
}

/**
 * Os quadros do workspace lidos do serviço `board`: a lista, todas as páginas, e, depois, cada quadro com os cards de
 * cada coluna, juntados por `collect`. A falha de um quadro não derruba a lista: os outros aparecem, e o nome dele vai
 * para os que não deu para ler. A leitura só falha inteira quando a lista de quadros falha, ou quando nenhum quadro
 * pôde ser lido.
 */
export function createHttpBoardsSource<L>(
  params: HttpBoardsSourceParams<L>,
): BoardsSource<L> {
  const { api, workspaceId, collect } = params;
  return {
    async load(at) {
      const [list, people] = await Promise.all([
        readAllPages((cursor) => api.board.listBoards({ workspaceId, cursor })),
        readMembers({ api, workspaceId }),
      ]);
      if (!list.ok) {
        return { kind: 'failed', message: boardErrorMessage(list.error) };
      }
      const reads = await inTurns({
        items: list.value,
        limit: BOARD_READ_LIMIT,
        run: (summary: BoardSummary) =>
          readBoard({ api, workspaceId, summary, people }),
      });
      const someRead = reads.some((read) => read.entry.content.kind === 'read');
      const failure = reads.find((read) => read.failure !== undefined)?.failure;
      if (!someRead && failure !== undefined) {
        return { kind: 'failed', message: failure };
      }
      const entries = reads.map((read) => read.entry);
      return collect({ entries, at });
    },
  };
}

export type HttpBoardRunsSourceParams = Omit<
  HttpBoardsSourceParams<LoadedBoardRuns>,
  'collect'
>;

/** As execuções lidas do serviço `board`, no workspace ativo. */
export function createHttpBoardRunsSource(
  params: HttpBoardRunsSourceParams,
): BoardRunsSource {
  return createHttpBoardsSource({ ...params, collect: collectRuns });
}
