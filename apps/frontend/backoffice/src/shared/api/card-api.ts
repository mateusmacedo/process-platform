import type { ApiResult } from './api-result';
import type { CardData, CardFieldChanges, Page } from './board-contract';
import { toCard, toPage } from './board-contract-readers';
import {
  boardPath,
  type Command,
  call,
  cardPath,
  commandHeaders,
  type OnBoard,
  type OnCard,
  withQuery,
} from './board-routes';
import { type CardDetailsApi, createCardDetailsApi } from './card-details-api';
import { type CardExtrasApi, createCardExtrasApi } from './card-extras-api';
import { type CardProcessApi, createCardProcessApi } from './card-process-api';
import { type CardTreeApi, createCardTreeApi } from './card-tree-api';
import type { HttpClient } from './http-client';

export interface CardsListing extends OnBoard {
  readonly columnId: string;
  readonly cursor?: string;
  readonly query?: string;
}

export interface CardCreation extends OnBoard, Command {
  readonly columnId: string;
  readonly title: string;
  readonly description?: string;
  readonly parentId?: string;
}

export interface CardEdit extends OnCard, Command {
  readonly title?: string;
  /** `null` tira a descrição. */
  readonly description?: string | null;
  /** Valores dos campos do tipo do cartão; `null` tira o valor do campo. */
  readonly fields?: CardFieldChanges;
}

export interface CardMove extends OnCard, Command {
  readonly columnId: string;
  /** Cartão da coluna de destino que fica logo depois; sem ele, o fim da coluna. */
  readonly beforeCardId?: string;
}

/**
 * As rotas dos cartões no serviço `board`, pelo BFF, na própria origem: a leitura é paginada por coluna, e cada ação é
 * um comando com a chave da intenção. O conteúdo, a posição, os extras e o processo do cartão (início à mão e
 * delegação) estão nas interfaces de cada capacidade.
 */
export interface CardApi
  extends CardDetailsApi,
    CardTreeApi,
    CardExtrasApi,
    CardProcessApi {
  readonly listCards: (
    listing: CardsListing,
  ) => Promise<ApiResult<Page<CardData>>>;
  readonly createCard: (creation: CardCreation) => Promise<ApiResult<CardData>>;
  readonly viewCard: (card: OnCard) => Promise<ApiResult<CardData>>;
  readonly editCard: (edit: CardEdit) => Promise<ApiResult<CardData>>;
  readonly moveCard: (move: CardMove) => Promise<ApiResult<CardData>>;
}

function cardsListPath(listing: CardsListing): string {
  const query = new URLSearchParams({ columnId: listing.columnId });
  if (listing.cursor) {
    query.set('cursor', listing.cursor);
  }
  if (listing.query) {
    query.set('query', listing.query);
  }
  return withQuery({ path: `${boardPath(listing)}/cards`, query });
}

function readCardsPage(body: unknown): Page<CardData> | null {
  return toPage({ value: body, read: toCard });
}

/** O cliente dos cartões sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createCardApi(client: HttpClient): CardApi {
  return {
    ...createCardDetailsApi(client),
    ...createCardTreeApi(client),
    ...createCardExtrasApi(client),
    ...createCardProcessApi(client),
    listCards: (listing) =>
      call({
        client,
        request: { method: 'GET', path: cardsListPath(listing) },
        read: readCardsPage,
      }),
    createCard: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${boardPath(creation)}/cards`,
          body: {
            columnId: creation.columnId,
            title: creation.title,
            description: creation.description,
            parentId: creation.parentId,
          },
          ...commandHeaders(creation),
        },
        read: toCard,
      }),
    viewCard: (card) =>
      call({
        client,
        request: { method: 'GET', path: cardPath(card) },
        read: toCard,
      }),
    editCard: (edit) =>
      call({
        client,
        request: {
          method: 'PATCH',
          path: cardPath(edit),
          body: {
            title: edit.title,
            description: edit.description,
            fields: edit.fields,
          },
          ...commandHeaders(edit),
        },
        read: toCard,
      }),
    moveCard: (move) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${cardPath(move)}/moves`,
          body: { columnId: move.columnId, beforeCardId: move.beforeCardId },
          ...commandHeaders(move),
        },
        read: toCard,
      }),
  };
}
