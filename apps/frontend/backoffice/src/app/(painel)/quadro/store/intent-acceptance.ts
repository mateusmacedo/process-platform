import { type ApiResult, failed, succeeded } from '@/shared/api/api-result';
import type { BoardApi } from '@/shared/api/board-api';
import type {
  BoardSummary,
  CardData,
  ColumnData,
} from '@/shared/api/board-contract';
import type { CardApi } from '@/shared/api/card-api';

import { type Board, findCard } from '../model/board';
import {
  boardRevisionKey,
  cardRevisionKey,
  columnRevisionKey,
  type RevisionBook,
} from './revision-book';
import {
  type WithColumnParams,
  withColumn,
  withSummary,
} from './service-board';
import {
  type CardPlacement,
  type ServiceCardParams,
  withCard,
} from './service-cards';

/** Os membros do espaço, lidos do `access`, para mostrar o nome de quem agiu e escolher o responsável. */
export interface WorkspacePeopleApi {
  readonly workspace: (
    workspaceId: string,
  ) => Promise<ApiResult<WorkspacePeople>>;
}

export interface WorkspacePeople {
  readonly members: readonly WorkspacePerson[];
}

export interface WorkspacePerson {
  readonly personId: string;
  readonly name: string;
}

/** As rotas do `board` que o quadro usa (o quadro e as colunas, e os cartões) e os membros do espaço. */
export interface BoardServiceApi {
  readonly board: BoardApi;
  readonly cards: CardApi;
  readonly people: WorkspacePeopleApi;
}

/** O quadro aberto, no workspace dele, e as revisões já lidas. */
export interface BoardScope {
  readonly api: BoardServiceApi;
  readonly workspaceId: string;
  readonly boardId: string;
  readonly revisions: RevisionBook;
}

/** O que reler depois da resposta, porque ela mudou mais do que o recurso que voltou. */
export interface FollowUp {
  /** Cards na tela a reler, como o pai cuja contagem de filhos mudou. */
  readonly cards?: readonly (string | undefined)[];
  /** Reler as colunas e os catálogos, mantendo os cards lidos, para a contagem de cada coluna. */
  readonly layout?: boolean;
  /** Reler o quadro inteiro, com a primeira página de cada coluna, quando cards que a resposta não traz voltaram. */
  readonly board?: boolean;
}

/** O que o serviço aceitou: como o quadro fica, o id do que a intenção criou e o que reler depois. */
export interface Accepted {
  readonly apply: (board: Board) => Board;
  readonly createdId?: string;
  /** Decide o que reler a partir do quadro de antes da resposta. */
  readonly followUp?: (before: Board) => FollowUp;
}

export type Outcome = Promise<ApiResult<Accepted>>;

export interface IntentRequest<T> {
  readonly scope: BoardScope;
  readonly intent: T;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

export interface ParentOnScreenParams {
  readonly board: Board;
  readonly cardId: string;
}

/** O pai do card na tela, cuja contagem de filhos muda com o que acontece com o card. */
export function parentOnScreen({
  board,
  cardId,
}: ParentOnScreenParams): string | undefined {
  return findCard({ lanes: board.lanes, cardId })?.card.parentId;
}

export interface SummaryAcceptance {
  readonly scope: BoardScope;
  readonly sent: Promise<ApiResult<BoardSummary>>;
}

export async function acceptSummary({
  scope,
  sent,
}: SummaryAcceptance): Outcome {
  const result = await sent;
  if (!result.ok) {
    return result;
  }
  const summary = result.value;
  scope.revisions.note({
    key: boardRevisionKey(summary.id),
    revision: summary.revision,
  });
  return succeeded({ apply: (board) => withSummary({ board, summary }) });
}

export interface ColumnAcceptance {
  readonly scope: BoardScope;
  readonly sent: Promise<ApiResult<ColumnData>>;
  readonly apply?: (params: WithColumnParams) => Board;
  readonly created?: boolean;
}

export async function acceptColumn(params: ColumnAcceptance): Outcome {
  const { scope, sent, apply = withColumn, created = false } = params;
  const result = await sent;
  if (!result.ok) {
    return result;
  }
  const column = result.value;
  scope.revisions.note({
    key: columnRevisionKey(column.id),
    revision: column.revision,
  });
  return succeeded({
    apply: (board) => apply({ board, column }),
    createdId: created ? column.id : undefined,
  });
}

export interface RemovalAcceptance {
  readonly sent: Promise<ApiResult<void>>;
  readonly apply: (board: Board) => Board;
}

export async function acceptRemoval({
  sent,
  apply,
}: RemovalAcceptance): Outcome {
  const result = await sent;
  return result.ok ? succeeded({ apply }) : result;
}

export interface CardAcceptance {
  readonly scope: BoardScope;
  readonly sent: Promise<ApiResult<CardData>>;
  /** Onde o card fica na coluna; sem ele, no mesmo lugar. */
  readonly placement?: CardPlacement;
  /** A intenção criou o card que voltou. */
  readonly created?: boolean;
  /** Como o quadro fica com o card; sem ele, o card no lugar pedido. */
  readonly apply?: (params: ServiceCardParams) => Board;
  readonly followUp?: (params: CardFollowUpParams) => FollowUp;
}

/** O quadro de antes da resposta e o card que voltou, para decidir o que reler. */
export interface CardFollowUpParams {
  readonly before: Board;
  readonly card: CardData;
}

/** O card que voltou do comando, com a revisão anotada para a próxima edição. */
export async function acceptCard(params: CardAcceptance): Outcome {
  const { scope, sent, placement = { kind: 'keep' }, created = false } = params;
  const result = await sent;
  if (!result.ok) {
    return result;
  }
  const card = result.value;
  scope.revisions.note({
    key: cardRevisionKey(card.id),
    revision: card.revision,
  });
  const apply =
    params.apply ??
    ((change: ServiceCardParams) => withCard({ ...change, placement }));
  const followUp = params.followUp;
  return succeeded({
    apply: (board) => apply({ board, card }),
    createdId: created ? card.id : undefined,
    followUp: followUp ? (before) => followUp({ before, card }) : undefined,
  });
}

export interface LocalRefusalParams {
  readonly status: number;
  readonly code: string;
}

/** A recusa que o painel dá sem chamar o serviço, com o mesmo `code` que o serviço daria. */
export function localRefusal({
  status,
  code,
}: LocalRefusalParams): ApiResult<never> {
  return failed({
    kind: 'unexpected',
    status,
    problem: { type: code, title: code, status },
  });
}
