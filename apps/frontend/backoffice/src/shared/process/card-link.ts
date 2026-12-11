const BOARD_ROUTE = '/quadro';
const BOARD_PARAM = 'quadro';
const CARD_PARAM = 'card';

/** O endereço do quadro na tela de quadros. */
export function boardHref(boardId: string): string {
  const query = new URLSearchParams({ [BOARD_PARAM]: boardId });
  return `${BOARD_ROUTE}?${query.toString()}`;
}

export interface CardHrefParams {
  readonly boardId: string;
  /** O código do cartão (`QD-12`), que é o que o endereço do quadro abre. */
  readonly code: string;
}

/** O endereço que abre o cartão no quadro dele. */
export function cardHref({ boardId, code }: CardHrefParams): string {
  const query = new URLSearchParams({
    [BOARD_PARAM]: boardId,
    [CARD_PARAM]: code,
  });
  return `${BOARD_ROUTE}?${query.toString()}`;
}
