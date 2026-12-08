import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { BoardCatalogApi } from '@/shared/api/board-catalog-api';
import type { CardTypeData } from '@/shared/api/board-contract';
import type { ProblemField } from '@/shared/api/problem';
import { isRecord, type UnknownRecord } from '@/shared/process/stored-values';

import {
  boardCards,
  type FakeBoard,
  type FakeCardType,
  NOT_FOUND,
  refusal,
  STALE_REVISION,
} from './fake-board-records';
import { cardTypeOf } from './fake-board-views';
import type { FakeWorld } from './fake-board-world';
import type { CatalogRequest, OnEntryParams } from './fake-catalog-entries';

const MAX_FIELDS = 30;
const TITLE_MAX_LENGTH = 80;
const OPTIONS_MAX = 50;

interface PropertyRefusalsParams {
  readonly name: string;
  readonly property: unknown;
}

function propertyRefusals({
  name,
  property,
}: PropertyRefusalsParams): ProblemField[] {
  const refusals: ProblemField[] = [];
  const path = `properties.${name}`;
  const title = isRecord(property) ? property.title : undefined;
  if (
    typeof title !== 'string' ||
    title.trim() === '' ||
    title.length > TITLE_MAX_LENGTH
  ) {
    refusals.push({
      name: `${path}.title`,
      message:
        'O campo precisa de title, o rótulo da tela, com até 80 caracteres.',
    });
  }
  const options = isRecord(property) ? property.enum : undefined;
  const badOptions =
    options !== undefined &&
    (!Array.isArray(options) ||
      options.length === 0 ||
      options.length > OPTIONS_MAX);
  if (badOptions) {
    refusals.push({
      name: `${path}.enum`,
      message: 'enum lista de 1 a 50 opções de texto, até 80 caracteres.',
    });
  }
  return refusals;
}

/** O que o serviço recusa no recorte de JSON Schema dos campos; só o que os testes da tela precisam. */
function schemaRefusals(schema: UnknownRecord): ProblemField[] {
  const properties = isRecord(schema.properties) ? schema.properties : {};
  const entries = Object.entries(properties);
  if (entries.length > MAX_FIELDS) {
    return [
      {
        name: 'properties',
        message: 'O tipo de cartão tem no máximo 30 campos.',
      },
    ];
  }
  const refusals: ProblemField[] = [];
  for (const [name, property] of entries) {
    refusals.push(...propertyRefusals({ name, property }));
  }
  return refusals;
}

type CardTypesApi = Pick<
  BoardCatalogApi,
  'addCardType' | 'changeCardType' | 'defineCardTypeFields' | 'removeCardType'
>;

interface TypeRequest extends CatalogRequest {
  readonly typeId: string;
}

function onType<T>({
  world,
  request,
  run,
}: OnEntryParams<TypeRequest, FakeCardType, T>): ApiResult<T> {
  return world.onBoard({
    boardId: request.boardId,
    run: (board) => {
      const entry = board.cardTypes.find((item) => item.id === request.typeId);
      if (!entry) {
        return refusal(NOT_FOUND);
      }
      if (
        request.revision !== undefined &&
        request.revision !== entry.revision
      ) {
        return refusal(STALE_REVISION);
      }
      return run({ board, entry });
    },
  });
}

interface ChangedTypeParams {
  readonly world: FakeWorld;
  readonly board: FakeBoard;
  readonly typeId: string;
  readonly change: (type: FakeCardType) => FakeCardType;
}

/** Grava o tipo mudado com a revisão nova e o devolve com a contagem dos cards dele. */
function changedType({
  world,
  board,
  typeId,
  change,
}: ChangedTypeParams): ApiResult<CardTypeData> {
  const cardTypes = board.cardTypes.map((type) =>
    type.id === typeId
      ? { ...change(type), revision: type.revision + 1 }
      : type,
  );
  const next = { ...board, cardTypes };
  world.saveBoard(next);
  const type = cardTypes.find((item) => item.id === typeId);
  return type
    ? succeeded(cardTypeOf({ board: next, type }))
    : refusal(NOT_FOUND);
}

function defineCardTypeFieldsRoute(
  world: FakeWorld,
): BoardCatalogApi['defineCardTypeFields'] {
  return (definition) =>
    world.handle({
      call: { method: 'defineCardTypeFields', ...definition },
      run: () =>
        onType({
          world,
          request: { ...definition, revision: undefined },
          run: ({ board, entry }) => {
            const refused = schemaRefusals(definition.fields);
            if (refused.length > 0) {
              return refusal({
                status: 400,
                code: 'invalid_input',
                fields: refused,
              });
            }
            return changedType({
              world,
              board,
              typeId: entry.id,
              change: (type) => ({ ...type, fields: definition.fields }),
            });
          },
        }),
    });
}

function removeCardTypeRoute(
  world: FakeWorld,
): BoardCatalogApi['removeCardType'] {
  return (removal) =>
    world.handle({
      call: { method: 'removeCardType', ...removal },
      run: () =>
        onType({
          world,
          request: removal,
          run: ({ board, entry }) => {
            const inUse = boardCards(board).some(
              (card) => card.typeId === entry.id,
            );
            if (inUse) {
              return refusal({ status: 409, code: 'card_type_in_use' });
            }
            const cardTypes = board.cardTypes.filter(
              (item) => item.id !== entry.id,
            );
            world.saveBoard({ ...board, cardTypes });
            return succeeded(undefined);
          },
        }),
    });
}

/** Os tipos de cartão do quadro, com os campos de cada um. */
export function createFakeCardTypes(world: FakeWorld): CardTypesApi {
  return {
    addCardType: (creation) =>
      world.handle({
        call: { method: 'addCardType', ...creation },
        run: () =>
          world.onBoard({
            boardId: creation.boardId,
            run: (board) => {
              const type: FakeCardType = {
                id: world.nextId('t'),
                name: creation.name,
                color: creation.color,
                fields: creation.fields ?? {},
                revision: 1,
              };
              const next = { ...board, cardTypes: [...board.cardTypes, type] };
              world.saveBoard(next);
              return succeeded(cardTypeOf({ board: next, type }));
            },
          }),
      }),
    changeCardType: (change) =>
      world.handle({
        call: { method: 'changeCardType', ...change },
        run: () =>
          onType({
            world,
            request: change,
            run: ({ board, entry }) =>
              changedType({
                world,
                board,
                typeId: entry.id,
                change: (type) => ({
                  ...type,
                  name: change.name ?? type.name,
                  color: change.color ?? type.color,
                }),
              }),
          }),
      }),
    defineCardTypeFields: defineCardTypeFieldsRoute(world),
    removeCardType: removeCardTypeRoute(world),
  };
}
