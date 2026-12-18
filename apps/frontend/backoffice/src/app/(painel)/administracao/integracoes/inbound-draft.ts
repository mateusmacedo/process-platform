import type { InboundCreationFields } from '@/shared/api/inbound-integration-api';
import type { InboundKind } from '@/shared/api/inbound-integration-contract';

/** O que a pessoa digita no formulário de uma integração de entrada, antes de virar o pedido. */
export interface InboundDraft {
  readonly name: string;
  readonly kind: InboundKind;
  readonly boardId: string;
  readonly columnId: string;
  readonly enabled: boolean;
}

/** Os problemas de cada campo, por nome; campo sem problema não aparece. */
export type InboundProblems = Readonly<
  Partial<Record<'name' | 'boardId' | 'columnId', string>>
>;

export const NAME_REQUIRED_TEXT = 'Dê um nome para a integração.';
export const BOARD_REQUIRED_TEXT = 'Escolha o quadro onde o cartão entra.';
export const COLUMN_REQUIRED_TEXT = 'Escolha a coluna onde o cartão entra.';

/** Um rascunho novo: cria cartão, ligada, sem quadro nem coluna escolhidos. */
export function emptyInboundDraft(): InboundDraft {
  return {
    name: '',
    kind: 'CREATE_CARD',
    boardId: '',
    columnId: '',
    enabled: true,
  };
}

/** Os problemas que o painel já sabe apontar antes de mandar o pedido. */
export function inboundProblems(draft: InboundDraft): InboundProblems {
  const problems: Partial<Record<'name' | 'boardId' | 'columnId', string>> = {};
  if (draft.name.trim() === '') {
    problems.name = NAME_REQUIRED_TEXT;
  }
  if (draft.kind === 'CREATE_CARD' && draft.boardId === '') {
    problems.boardId = BOARD_REQUIRED_TEXT;
  }
  if (draft.kind === 'CREATE_CARD' && draft.columnId === '') {
    problems.columnId = COLUMN_REQUIRED_TEXT;
  }
  return problems;
}

/**
 * Os campos do pedido. `SIGNAL_RUN` não leva alvo, e o nome vai sem espaços nas pontas. Com o rascunho válido o alvo
 * de `CREATE_CARD` existe; sem ele, o pedido nem sai (ver `inboundProblems`).
 */
export function inboundCreationFields(
  draft: InboundDraft,
): InboundCreationFields {
  const name = draft.name.trim();
  if (draft.kind === 'SIGNAL_RUN') {
    return { name, kind: 'SIGNAL_RUN', target: null, enabled: draft.enabled };
  }
  return {
    name,
    kind: 'CREATE_CARD',
    target: { boardId: draft.boardId, columnId: draft.columnId },
    enabled: draft.enabled,
  };
}
