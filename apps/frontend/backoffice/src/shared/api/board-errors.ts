import type { ApiError } from './api-result';
import type { ProblemField } from './problem';

/** Os `code` que o serviço `board` e o BFF devolvem nas rotas do quadro. */
export type BoardErrorCode =
  | 'invalid_input'
  | 'forbidden'
  | 'not_found'
  | 'conflict'
  | 'precondition_failed'
  | 'column_wip_limit'
  | 'column_locked'
  | 'column_has_cards'
  | 'column_wip_below_occupancy'
  | 'board_has_cards'
  | 'idempotency_key_reused'
  | 'invalid_card_fields'
  | 'card_type_in_use'
  | 'attachment_too_large'
  | 'card_blocked'
  | 'legacy_field_too_large'
  | 'unauthenticated'
  | 'payload_too_large'
  | 'board_unavailable';

const SESSION_EXPIRED = 'Sua sessão expirou. Entre de novo para continuar.';
const UNAUTHORIZED = 401;

/** O texto de tela de cada `code`; quem resolve o texto é o painel, e não a mensagem do serviço. */
export const BOARD_ERROR_MESSAGES: Readonly<Record<BoardErrorCode, string>> = {
  invalid_input: 'O quadro recusou os dados enviados. Confira e tente de novo.',
  forbidden: 'Você não tem permissão para fazer isso neste espaço.',
  not_found: 'Este item não está mais no quadro. Ele pode ter sido removido.',
  conflict:
    'O quadro não aceitou a mudança, porque ela não combina com o estado atual dele.',
  precondition_failed:
    'Este item mudou em outro lugar depois que você o abriu. A tela já mostra a versão atual; faça a mudança de novo.',
  column_wip_limit:
    'A coluna de destino está no limite de cartões. Seu cartão continua onde estava.',
  column_locked:
    'A coluna está travada: nenhum cartão entra nem sai dela, e ela não muda de lugar.',
  column_has_cards:
    'A coluna ainda tem cartões. Mova ou arquive os cartões antes de removê-la.',
  column_wip_below_occupancy:
    'O limite não pode ficar abaixo do número de cartões que a coluna já tem.',
  board_has_cards:
    'O quadro ainda tem cartões. Só dá para excluir um quadro sem cartões.',
  idempotency_key_reused:
    'Esta ação já foi enviada com outros dados. Faça a mudança de novo.',
  invalid_card_fields: 'Confira os campos do tipo do cartão.',
  card_type_in_use:
    'O tipo está em uso por algum cartão e não pode ser excluído.',
  attachment_too_large:
    'O arquivo passa de 500 KB, o tamanho máximo de um anexo.',
  card_blocked:
    'O cartão não pode ir para a coluna de conclusão enquanto tiver bloqueios ou filhos pendentes.',
  legacy_field_too_large:
    'A execução do processo ficou grande demais para gravar. Conclua ou retire o processo e tente de novo.',
  unauthenticated: SESSION_EXPIRED,
  payload_too_large: 'O envio passa do tamanho que o painel aceita.',
  board_unavailable:
    'O serviço do quadro não respondeu a tempo. Tente de novo em instantes.',
};

function isBoardErrorCode(code: string): code is BoardErrorCode {
  return Object.hasOwn(BOARD_ERROR_MESSAGES, code);
}

/** O `code` do erro, quando o serviço ou o BFF mandou um. */
export function boardErrorCode(error: ApiError): string | undefined {
  return error.problem?.type;
}

function describeFields(fields: readonly ProblemField[]): string {
  const parts: string[] = [];
  for (const field of fields) {
    const reason = field.message.trim();
    parts.push(reason === '' ? field.name : `${field.name}: ${reason}`);
  }
  return `${parts.join('; ')}.`;
}

/**
 * O texto de tela de um erro das rotas do quadro: o do `code`, com os campos recusados quando vierem, ou, sem um `code`
 * conhecido, a mensagem padrão do painel para o tipo de falha.
 */
export function boardErrorMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return SESSION_EXPIRED;
  }
  const code = boardErrorCode(error);
  if (code === undefined || !isBoardErrorCode(code)) {
    return error.message;
  }
  const message = BOARD_ERROR_MESSAGES[code];
  const fields = error.problem?.fields ?? [];
  if (fields.length === 0) {
    return message;
  }
  return `${message} ${describeFields(fields)}`;
}

export interface WipRefusal {
  /** Coluna de destino, que recusou a entrada. */
  readonly columnName: string;
  readonly occupancy: number;
  readonly limit: number;
  /** Coluna em que o cartão continua. */
  readonly currentColumnName: string;
}

function cardsCount(count: number): string {
  return count === 1 ? 'cartão' : 'cartões';
}

/** O `409 column_wip_limit` com os nomes que a tela conhece: "Em andamento está com 3 de 3 cartões. Seu cartão continua em A fazer." */
export function wipLimitMessage(refusal: WipRefusal): string {
  const { columnName, occupancy, limit, currentColumnName } = refusal;
  return `${columnName} está com ${occupancy} de ${limit} ${cardsCount(limit)}. Seu cartão continua em ${currentColumnName}.`;
}
