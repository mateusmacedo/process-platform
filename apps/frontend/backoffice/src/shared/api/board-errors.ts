import {
  type ApiError,
  SESSION_EXPIRED_MESSAGE,
  supportedText,
} from './api-result';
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
  | 'card_guarded_column'
  | 'card_has_active_run'
  | 'task_closed'
  | 'task_delegated'
  | 'task_unavailable'
  | 'run_paused'
  | 'unauthenticated'
  | 'payload_too_large'
  | 'board_unavailable'
  | 'binding_invalid'
  | 'process_unavailable'
  | 'column_in_use'
  | 'capacity_wait_not_expired'
  | 'automation_invalid';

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
    'A coluna de destino está no limite de cartões: nada mudou no quadro.',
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
    'O cartão não pode ir para a coluna de conclusão enquanto tiver bloqueios, filhos pendentes ou a etapa delegada ainda pedir dados.',
  card_guarded_column:
    'A coluna é protegida pelo processo vinculado: o cartão só entra nela levado pelo processo.',
  card_has_active_run:
    'O cartão já tem um processo em curso. Cancele o processo antes de começar outro ou de arquivar o cartão.',
  task_closed:
    'A etapa já foi decidida ou fechada. Atualize o cartão para ver o processo como está.',
  task_delegated: 'A etapa já foi delegada a outro cartão filho.',
  task_unavailable:
    'O serviço de tarefas não respondeu a tempo, e nada mudou. Tente de novo em instantes.',
  run_paused: 'O processo está pausado: a etapa só anda depois da retomada.',
  unauthenticated: SESSION_EXPIRED_MESSAGE,
  payload_too_large: 'O envio passa do tamanho que o painel aceita.',
  board_unavailable:
    'O serviço do quadro não respondeu a tempo. Tente de novo em instantes.',
  binding_invalid:
    'O vínculo não pode ser ativado: confira os campos marcados.',
  process_unavailable:
    'O serviço de processos não respondeu a tempo, e nada foi gravado. Tente de novo em instantes.',
  column_in_use:
    'A coluna é usada por um vínculo de processo do quadro. Mude o vínculo antes de remover a coluna.',
  capacity_wait_not_expired:
    'A espera por vaga deste cartão não está vencida: ela já voltou à fila ou o cartão já entrou na coluna. A tela já mostra a situação atual.',
  automation_invalid:
    'A automação não confere com o quadro. Confira os campos marcados.',
};

function isBoardErrorCode(code: string): code is BoardErrorCode {
  return Object.hasOwn(BOARD_ERROR_MESSAGES, code);
}

/** O `code` do erro, quando o serviço ou o BFF mandou um. */
export function boardErrorCode(error: ApiError): string | undefined {
  return error.problem?.type;
}

/** O que cada ação de `allowedActions` pede da pessoa, no lugar do movimento recusado. */
const ALLOWED_ACTION_TEXT: Readonly<Record<string, string>> = {
  decide_task: 'decidir a etapa no painel do cartão',
  cancel_run: 'cancelar o processo no painel do cartão',
  start_run: 'iniciar o processo no painel do cartão',
};

function describeActions(actions: readonly string[]): string {
  const texts: string[] = [];
  for (const action of actions) {
    const text = ALLOWED_ACTION_TEXT[action];
    if (text !== undefined) {
      texts.push(text);
    }
  }
  return texts.length === 0 ? '' : ` O que dá para fazer: ${texts.join('; ')}.`;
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
    return SESSION_EXPIRED_MESSAGE;
  }
  const code = boardErrorCode(error);
  if (code === undefined || !isBoardErrorCode(code)) {
    return error.message;
  }
  const actions = describeActions(error.problem?.allowedActions ?? []);
  const message = supportedText({
    text: `${BOARD_ERROR_MESSAGES[code]}${actions}`,
    error,
  });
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
