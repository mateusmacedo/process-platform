import { foldedText } from '@/shared/process/text-match';
import {
  type Board,
  type BoardCard,
  type BoardCardType,
  type BoardLane,
  updateCardIn,
} from './board';
import { nextId } from './ids';

/** Nome do tipo do card que não tem tipo escolhido. */
export const DEFAULT_CARD_TYPE_NAME = 'Cartão';

export function nextCardTypeId(types: readonly BoardCardType[]): string {
  return nextId({ prefix: 'type', taken: types.map((type) => type.id) });
}

/** Tipos do catálogo do quadro, na ordem em que foram criados. */
export function cardTypesOf(
  board: Pick<Board, 'config'>,
): readonly BoardCardType[] {
  return board.config.cardTypes ?? [];
}

export interface CardTypeOfParams {
  readonly card: Pick<BoardCard, 'typeId'>;
  readonly types: readonly BoardCardType[];
}

/** Tipo do card; `undefined` para o card do tipo padrão ou com um tipo que não existe mais no catálogo. */
export function cardTypeOf(
  params: CardTypeOfParams,
): BoardCardType | undefined {
  const { card, types } = params;
  if (card.typeId === undefined) {
    return undefined;
  }
  return types.find((type) => type.id === card.typeId);
}

/** Nome do tipo do card, com o tipo padrão quando ele não tem um do catálogo. */
export function cardTypeName(params: CardTypeOfParams): string {
  return cardTypeOf(params)?.name ?? DEFAULT_CARD_TYPE_NAME;
}

interface NameTakenParams {
  readonly types: readonly BoardCardType[];
  readonly name: string;
  readonly exceptId?: string;
}

/** Outro tipo já usa o nome, sem contar maiúsculas e acentos; o nome do tipo padrão também conta. */
function nameTaken(params: NameTakenParams): boolean {
  const wanted = foldedText(params.name);
  if (wanted === foldedText(DEFAULT_CARD_TYPE_NAME)) {
    return true;
  }
  return params.types.some(
    (type) => type.id !== params.exceptId && foldedText(type.name) === wanted,
  );
}

function withTypes(params: {
  readonly board: Board;
  readonly types: readonly BoardCardType[];
}): Board {
  const { board, types } = params;
  return {
    ...board,
    config: {
      ...board.config,
      cardTypes: types.length > 0 ? types : undefined,
    },
  };
}

export interface CreateCardTypeParams {
  readonly board: Board;
  readonly cardType: BoardCardType;
}

/** Cria o tipo no catálogo. Nome vazio ou repetido não cria nada. */
export function createCardType(params: CreateCardTypeParams): Board {
  const { board, cardType } = params;
  const types = cardTypesOf(board);
  const name = cardType.name.trim();
  if (!name || nameTaken({ types, name })) {
    return board;
  }
  return withTypes({ board, types: [...types, { ...cardType, name }] });
}

export interface UpdateCardTypeParams {
  readonly board: Board;
  readonly typeId: string;
  readonly patch: Partial<Pick<BoardCardType, 'name' | 'color'>>;
}

/** Renomeia ou troca a cor do tipo; nome vazio ou de outro tipo mantém o anterior. */
export function updateCardType(params: UpdateCardTypeParams): Board {
  const { board, typeId, patch } = params;
  const types = cardTypesOf(board);
  const current = types.find((type) => type.id === typeId);
  if (!current) {
    return board;
  }
  const typed = patch.name?.trim();
  const name =
    typed && !nameTaken({ types, name: typed, exceptId: typeId })
      ? typed
      : current.name;
  const color = patch.color ?? current.color;
  if (name === current.name && color === current.color) {
    return board;
  }
  const updated = types.map((type) =>
    type.id === typeId ? { ...type, name, color } : type,
  );
  return withTypes({ board, types: updated });
}

export interface CardTypeUseParams {
  readonly board: Board;
  readonly typeId: string;
}

/** Quantos cards usam o tipo, contando os arquivados. */
export function cardTypeUseCount(params: CardTypeUseParams): number {
  const { board, typeId } = params;
  let count = 0;
  for (const lane of board.lanes) {
    for (const card of lane.cards) {
      if (card.typeId === typeId) {
        count += 1;
      }
    }
  }
  for (const entry of board.archive) {
    for (const archived of entry.cards) {
      if (archived.card.typeId === typeId) {
        count += 1;
      }
    }
  }
  return count;
}

/**
 * Exclui o tipo do catálogo. WHY: o tipo em uso, inclusive por card arquivado, não sai; trocar o tipo de cards em
 * lote, sem a pessoa ver quais, apagaria uma informação que ela escolheu.
 */
export function removeCardType(params: CardTypeUseParams): Board {
  const { board, typeId } = params;
  const types = cardTypesOf(board);
  if (!types.some((type) => type.id === typeId)) {
    return board;
  }
  if (cardTypeUseCount({ board, typeId }) > 0) {
    return board;
  }
  return withTypes({
    board,
    types: types.filter((type) => type.id !== typeId),
  });
}

export interface SetCardTypeParams {
  readonly lanes: readonly BoardLane[];
  readonly cardId: string;
  /** Tipo do catálogo; `undefined` volta o card ao tipo padrão. */
  readonly typeId: string | undefined;
}

/** Troca o tipo do card. */
export function setCardType(params: SetCardTypeParams): readonly BoardLane[] {
  const { lanes, cardId, typeId } = params;
  return updateCardIn({
    lanes,
    cardId,
    update: (card) => (card.typeId === typeId ? card : { ...card, typeId }),
  });
}
