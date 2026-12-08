import type { ApiResult } from './api-result';
import type { BoardSummary, CardData } from './board-contract';
import { toBoardSummary, toCard } from './board-contract-readers';
import {
  boardPath,
  type Command,
  call,
  cardPath,
  commandHeaders,
  type OnBoard,
  type OnCard,
} from './board-routes';
import type { HttpClient, HttpRequest } from './http-client';

/** Campo de transição do cartão: a execução do processo, ou a etapa de outro cartão que ele executa. */
export type CardLegacyField = 'process' | 'stepOf';

export interface CardLegacyChoice extends OnCard, Command {
  readonly field: CardLegacyField;
  /** O objeto JSON guardado sem leitura pelo serviço; `null` tira o campo. */
  readonly value: object | null;
}

export interface BindingsChoice extends OnBoard, Command {
  /** Os vínculos e os roteiros do quadro, objeto JSON guardado sem leitura pelo serviço; `null` tira o campo. */
  readonly value: object | null;
}

/** Os campos de transição do cartão, que o motor de processos do navegador lê e grava. */
export interface CardLegacyApi {
  readonly storeCardLegacy: (
    choice: CardLegacyChoice,
  ) => Promise<ApiResult<CardData>>;
}

/** O campo de transição do quadro, com os vínculos e os roteiros do motor do navegador. */
export interface BoardLegacyApi {
  readonly storeLegacyBindings: (
    choice: BindingsChoice,
  ) => Promise<ApiResult<BoardSummary>>;
}

const CARD_LEGACY_ROUTES: Readonly<Record<CardLegacyField, string>> = {
  process: 'legacy-process',
  stepOf: 'legacy-step-of',
};

interface LegacyRequestParams {
  readonly path: string;
  readonly value: object | null;
  readonly command: Command;
}

function legacyRequest(params: LegacyRequestParams): HttpRequest {
  const { path, value, command } = params;
  if (value === null) {
    return { method: 'DELETE', path, ...commandHeaders(command) };
  }
  return { method: 'PUT', path, body: value, ...commandHeaders(command) };
}

export function createCardLegacyApi(client: HttpClient): CardLegacyApi {
  return {
    storeCardLegacy: (choice) =>
      call({
        client,
        request: legacyRequest({
          path: `${cardPath(choice)}/${CARD_LEGACY_ROUTES[choice.field]}`,
          value: choice.value,
          command: choice,
        }),
        read: toCard,
      }),
  };
}

export function createBoardLegacyApi(client: HttpClient): BoardLegacyApi {
  return {
    storeLegacyBindings: (choice) =>
      call({
        client,
        request: legacyRequest({
          path: `${boardPath(choice)}/legacy-bindings`,
          value: choice.value,
          command: choice,
        }),
        read: toBoardSummary,
      }),
  };
}
