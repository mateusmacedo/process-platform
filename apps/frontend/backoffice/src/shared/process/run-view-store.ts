import type { ProcessRun } from './run';

/** Situação de uma execução, como o quadro a entrega à página do diagrama. */
export interface RunView {
  /** Identifica a execução: o id do quadro, `:` e o id do card (ver `runViewRef`). */
  readonly ref: string;
  readonly definitionId: string;
  /** Versão em que a execução começou; é o desenho dela que o diagrama mostra. */
  readonly version: number;
  readonly processName: string;
  /** Como o card aparece para o usuário: o código e o título dele. */
  readonly cardLabel: string;
  /** Endereço do card no quadro, para a página do diagrama trazer o usuário de volta. */
  readonly backHref: string;
  readonly run: ProcessRun;
  /** Quando a situação foi gravada (ISO 8601). */
  readonly savedAt: string;
}

/** Endereço do quadro: a volta quando a situação não traz um endereço de card que sirva. */
export const BOARD_HREF = '/quadro';

export interface RunViewRefParams {
  readonly boardId: string;
  readonly cardId: string;
}

/** Referência da execução de um card, usada no endereço da página do diagrama (`?ref=`). */
export function runViewRef(params: RunViewRefParams): string {
  const { boardId, cardId } = params;
  return `${boardId}:${cardId}`;
}

/**
 * Lê a referência do endereço da página do diagrama; `null` quando ela não veio ou não tem o id do quadro e o do card.
 * O id do quadro vai até o primeiro `:`, e o resto é o id do card.
 */
export function parseRunViewRef(ref: string | null): RunViewRefParams | null {
  if (ref === null) {
    return null;
  }
  const separator = ref.indexOf(':');
  const boardId = ref.slice(0, separator);
  const cardId = ref.slice(separator + 1);
  if (separator < 0 || boardId === '' || cardId === '') {
    return null;
  }
  return { boardId, cardId };
}
