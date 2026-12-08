import type { UnknownRecord } from '@/shared/process/stored-values';

import type { ApiResult } from './api-result';
import type { BoardColor, CardTypeData } from './board-contract';
import { toCardType } from './board-contract-readers';
import {
  boardPath,
  type Command,
  call,
  callRevision,
  commandHeaders,
  nothing,
  type OnBoard,
  segment,
} from './board-routes';
import { type RevisedLabelData, toRevisedLabel } from './card-extras-contract';
import type { HttpClient } from './http-client';

export interface OnCardType extends OnBoard {
  readonly typeId: string;
}

export interface OnLabel extends OnBoard {
  readonly labelId: string;
}

export interface CardTypeCreation extends OnBoard, Command {
  readonly name: string;
  readonly color: BoardColor;
  /** Recorte de JSON Schema 2020-12 dos campos do tipo. */
  readonly fields?: UnknownRecord;
}

export interface CardTypeChange extends OnCardType, Command {
  readonly name?: string;
  readonly color?: BoardColor;
}

export interface CardTypeFields extends OnCardType, Command {
  /** Recorte de JSON Schema 2020-12 dos campos do tipo. */
  readonly fields: UnknownRecord;
}

export interface CardTypeRemoval extends OnCardType, Command {}

export interface LabelCreation extends OnBoard, Command {
  readonly name: string;
  readonly color: BoardColor;
}

export interface LabelChange extends OnLabel, Command {
  readonly name?: string;
  readonly color?: BoardColor;
}

export interface LabelRemoval extends OnLabel, Command {}

/** Os catálogos do quadro: tipos de cartão, com os campos de cada um, e etiquetas. */
export interface BoardCatalogApi {
  readonly addCardType: (
    creation: CardTypeCreation,
  ) => Promise<ApiResult<CardTypeData>>;
  readonly changeCardType: (
    change: CardTypeChange,
  ) => Promise<ApiResult<CardTypeData>>;
  readonly defineCardTypeFields: (
    definition: CardTypeFields,
  ) => Promise<ApiResult<CardTypeData>>;
  readonly removeCardType: (
    removal: CardTypeRemoval,
  ) => Promise<ApiResult<void>>;
  readonly addLabel: (
    creation: LabelCreation,
  ) => Promise<ApiResult<RevisedLabelData>>;
  readonly changeLabel: (
    change: LabelChange,
  ) => Promise<ApiResult<RevisedLabelData>>;
  /** Tira a etiqueta do catálogo e dos cartões; devolve a revisão nova do quadro. */
  readonly removeLabel: (
    removal: LabelRemoval,
  ) => Promise<ApiResult<number | null>>;
}

function cardTypePath(on: OnCardType): string {
  return `${boardPath(on)}/card-types/${segment(on.typeId)}`;
}

function labelPath(on: OnLabel): string {
  return `${boardPath(on)}/labels/${segment(on.labelId)}`;
}

type CardTypeRoutes = Pick<
  BoardCatalogApi,
  'addCardType' | 'changeCardType' | 'defineCardTypeFields' | 'removeCardType'
>;

function createCardTypeRoutes(client: HttpClient): CardTypeRoutes {
  return {
    addCardType: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${boardPath(creation)}/card-types`,
          body: {
            name: creation.name,
            color: creation.color,
            fields: creation.fields,
          },
          ...commandHeaders(creation),
        },
        read: toCardType,
      }),
    changeCardType: (change) =>
      call({
        client,
        request: {
          method: 'PATCH',
          path: cardTypePath(change),
          body: { name: change.name, color: change.color },
          ...commandHeaders(change),
        },
        read: toCardType,
      }),
    defineCardTypeFields: (definition) =>
      call({
        client,
        request: {
          method: 'PUT',
          path: `${cardTypePath(definition)}/fields`,
          body: definition.fields,
          ...commandHeaders(definition),
        },
        read: toCardType,
      }),
    removeCardType: (removal) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: cardTypePath(removal),
          ...commandHeaders(removal),
        },
        read: nothing,
      }),
  };
}

/** O cliente dos catálogos do quadro sobre o cliente da API do painel. */
export function createBoardCatalogApi(client: HttpClient): BoardCatalogApi {
  return {
    ...createCardTypeRoutes(client),
    addLabel: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${boardPath(creation)}/labels`,
          body: { name: creation.name, color: creation.color },
          ...commandHeaders(creation),
        },
        read: toRevisedLabel,
      }),
    changeLabel: (change) =>
      call({
        client,
        request: {
          method: 'PATCH',
          path: labelPath(change),
          body: { name: change.name, color: change.color },
          ...commandHeaders(change),
        },
        read: toRevisedLabel,
      }),
    removeLabel: (removal) =>
      callRevision({
        client,
        request: {
          method: 'DELETE',
          path: labelPath(removal),
          ...commandHeaders(removal),
        },
      }),
  };
}
