import { suggestionFailureMessage } from '@/shared/api/assistance-errors';

export const DEFAULT_BRANCH_NOTICE = 'Este é o caminho padrão';

/** O texto da falha de um pedido de regra; só `unknown_data` difere dos textos da descrição. */
export function ruleFailureMessage(failure: string | undefined): string {
  return failure === 'unknown_data'
    ? 'Não há dado anterior para o que você pediu'
    : suggestionFailureMessage(failure);
}
