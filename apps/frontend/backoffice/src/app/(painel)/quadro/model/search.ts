import type { BoardCard, BoardCardType, BoardLabel } from './board';
import { cardKey } from './card-key';

/** Texto para comparação: minúsculo e sem acentos. */
export function normalizeText(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase();
}

export interface CardMatchesQueryParams {
  readonly card: BoardCard;
  readonly query: string;
  readonly labels: readonly BoardLabel[];
  /** Prefixo do código dos cards do quadro. */
  readonly keyPrefix: string;
  /** Tipos do quadro, para a busca achar o card pelo nome do tipo. */
  readonly types?: readonly BoardCardType[];
}

/**
 * O card bate com a busca quando cada palavra dela aparece no título, na descrição, no código, no nome das etiquetas,
 * no nome do tipo ou nos itens do checklist. Busca vazia bate com tudo.
 */
export function cardMatchesQuery(params: CardMatchesQueryParams): boolean {
  const { card, query, labels, keyPrefix, types = [] } = params;
  const words = normalizeText(query).split(/\s+/).filter(Boolean);
  if (words.length === 0) {
    return true;
  }
  const labelNames = labels
    .filter((label) => card.labelIds?.includes(label.id))
    .map((label) => label.name);
  const typeName = types.find((type) => type.id === card.typeId)?.name ?? '';
  const haystack = normalizeText(
    [
      card.title,
      card.description ?? '',
      cardKey({ card, prefix: keyPrefix }),
      ...labelNames,
      typeName,
      ...(card.checklist ?? []).map((item) => item.text),
    ].join(' '),
  );
  return words.every((word) => haystack.includes(word));
}

export interface CardMatchesLabelsParams {
  readonly card: BoardCard;
  readonly labelIds: ReadonlySet<string>;
}

/** Sem etiqueta escolhida, todo card passa; com etiquetas, passa o card que tem qualquer uma delas. */
export function cardMatchesLabels(params: CardMatchesLabelsParams): boolean {
  const { card, labelIds } = params;
  return (
    labelIds.size === 0 || (card.labelIds ?? []).some((id) => labelIds.has(id))
  );
}

/** Chave do tipo padrão no filtro: vale para o card sem tipo e para o de um tipo que saiu do catálogo. */
export const DEFAULT_TYPE_KEY = '';

export interface CardMatchesTypesParams {
  readonly card: BoardCard;
  /** Tipos escolhidos no filtro, com `DEFAULT_TYPE_KEY` para o tipo padrão. */
  readonly typeKeys: ReadonlySet<string>;
  readonly types: readonly BoardCardType[];
}

/** Sem tipo escolhido, todo card passa; com tipos, passa o card de qualquer um deles. */
export function cardMatchesTypes(params: CardMatchesTypesParams): boolean {
  const { card, typeKeys, types } = params;
  if (typeKeys.size === 0) {
    return true;
  }
  const known = types.some((type) => type.id === card.typeId);
  const key =
    known && card.typeId !== undefined ? card.typeId : DEFAULT_TYPE_KEY;
  return typeKeys.has(key);
}
