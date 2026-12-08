import type { ApiResult } from './api-result';
import type { CardData, Page } from './board-contract';
import { toCard, toPage } from './board-contract-readers';
import {
  boardPath,
  type Command,
  call,
  cardPath,
  commandHeaders,
  type OnBoard,
  type OnCard,
  segment,
  withQuery,
} from './board-routes';
import { type RelationData, toRelations } from './card-extras-contract';
import type { HttpClient, HttpRequest } from './http-client';

export interface ParentChoice extends OnCard, Command {
  /** Cartão pai, do mesmo quadro; `null` solta o cartão. */
  readonly parentId: string | null;
}

export interface BlockerChoice extends OnCard, Command {
  /** Cartão do mesmo quadro que bloqueia este. */
  readonly blockerId: string;
  /** `true` faz o cartão bloquear; `false` deixa de bloquear. */
  readonly on: boolean;
}

/** Comando sobre o cartão inteiro, sem dados: arquivar, restaurar e copiar. */
export interface CardCommand extends OnCard, Command {}

export interface ArchiveListing extends OnBoard {
  readonly cursor?: string;
}

export interface RelationChoice extends OnCard, Command {
  /** Cartão de outro quadro do mesmo workspace. */
  readonly relatedCardId: string;
  /** `true` relaciona os dois cartões; `false` desfaz a relação. */
  readonly on: boolean;
}

/** A posição do cartão entre os outros: pai, bloqueios, arquivo, cópia e relações com cartões de outros quadros. */
export interface CardTreeApi {
  readonly chooseParent: (choice: ParentChoice) => Promise<ApiResult<CardData>>;
  readonly chooseBlocker: (
    choice: BlockerChoice,
  ) => Promise<ApiResult<CardData>>;
  /** Arquiva o cartão com os descendentes que estão nas colunas. */
  readonly archiveCard: (command: CardCommand) => Promise<ApiResult<CardData>>;
  /** Restaura o cartão arquivado com os descendentes que saíram com ele. */
  readonly restoreCard: (command: CardCommand) => Promise<ApiResult<CardData>>;
  /** Copia o cartão com os descendentes; devolve a cópia do cartão escolhido. */
  readonly copyCard: (command: CardCommand) => Promise<ApiResult<CardData>>;
  /** Os cartões arquivados do quadro, do mais recente ao mais antigo, sem os descendentes que saíram com eles. */
  readonly listArchive: (
    listing: ArchiveListing,
  ) => Promise<ApiResult<Page<CardData>>>;
  /** As relações do cartão, com a outra ponta como está agora. */
  readonly listRelations: (
    card: OnCard,
  ) => Promise<ApiResult<readonly RelationData[]>>;
  readonly chooseRelation: (
    choice: RelationChoice,
  ) => Promise<ApiResult<CardData>>;
}

function parentRequest(choice: ParentChoice): HttpRequest {
  const path = `${cardPath(choice)}/parent`;
  if (choice.parentId === null) {
    return { method: 'DELETE', path, ...commandHeaders(choice) };
  }
  return {
    method: 'PUT',
    path,
    body: { parentId: choice.parentId },
    ...commandHeaders(choice),
  };
}

function archiveListPath(listing: ArchiveListing): string {
  const query = new URLSearchParams();
  if (listing.cursor) {
    query.set('cursor', listing.cursor);
  }
  return withQuery({ path: `${boardPath(listing)}/archive`, query });
}

function readCardsPage(body: unknown): Page<CardData> | null {
  return toPage({ value: body, read: toCard });
}

interface CardActionParams {
  readonly command: CardCommand;
  /** A ação do cartão no fim do caminho, como `archive`. */
  readonly action: string;
}

/** O cliente da posição do cartão sobre o cliente da API do painel. */
export function createCardTreeApi(client: HttpClient): CardTreeApi {
  const send = (request: HttpRequest) =>
    call({ client, request, read: toCard });
  const onCard = ({ command, action }: CardActionParams): HttpRequest => ({
    method: 'POST',
    path: `${cardPath(command)}/${action}`,
    ...commandHeaders(command),
  });
  return {
    chooseParent: (choice) => send(parentRequest(choice)),
    chooseBlocker: (choice) =>
      send({
        method: choice.on ? 'PUT' : 'DELETE',
        path: `${cardPath(choice)}/blockers/${segment(choice.blockerId)}`,
        ...commandHeaders(choice),
      }),
    archiveCard: (command) => send(onCard({ command, action: 'archive' })),
    restoreCard: (command) => send(onCard({ command, action: 'restore' })),
    copyCard: (command) => send(onCard({ command, action: 'copies' })),
    listArchive: (listing) =>
      call({
        client,
        request: { method: 'GET', path: archiveListPath(listing) },
        read: readCardsPage,
      }),
    listRelations: (card) =>
      call({
        client,
        request: { method: 'GET', path: `${cardPath(card)}/relations` },
        read: toRelations,
      }),
    chooseRelation: (choice) =>
      send({
        method: choice.on ? 'PUT' : 'DELETE',
        path: `${cardPath(choice)}/relations/${segment(choice.relatedCardId)}`,
        ...commandHeaders(choice),
      }),
  };
}
