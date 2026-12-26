import {
  type ApiError,
  SESSION_EXPIRED_MESSAGE,
  supportedText,
} from './api-result';

/** O limite de integrações de entrada por workspace, como o `integration` o aplica. */
export const INBOUND_INTEGRATION_LIMIT = 20;

/** Os `code` que o serviço `integration` devolve nas rotas de integração de entrada, em `problem.type`. */
export type InboundErrorCode =
  | 'invalid_input'
  | 'forbidden'
  | 'not_found'
  | 'precondition_failed'
  | 'precondition_required'
  | 'idempotency_key_reused'
  | 'inbound_integration_invalid'
  | 'inbound_integration_limit_reached'
  | 'inbound_integration_removal_pending'
  | 'integration_unavailable';

const UNAUTHORIZED = 401;

/** O texto de tela de cada `code`; quem escreve o texto é o painel, e não a mensagem do serviço. */
export const INBOUND_ERROR_MESSAGES: Readonly<
  Record<InboundErrorCode, string>
> = {
  invalid_input:
    'O serviço recusou os dados da integração. Confira os campos e tente de novo.',
  forbidden:
    'Você não tem permissão para gerenciar as integrações deste espaço.',
  not_found: 'Esta integração não está mais no espaço. Recarregue a lista.',
  precondition_failed:
    'Esta integração mudou em outro lugar depois que você a abriu. Recarregue a lista e tente de novo.',
  precondition_required:
    'A mudança não informou a revisão da integração. Recarregue a lista e tente de novo.',
  idempotency_key_reused:
    'Este pedido conflita com outro já recebido. Recarregue a lista antes de tentar de novo.',
  inbound_integration_invalid:
    'O serviço recusou um campo da integração. Confira o nome e o alvo.',
  inbound_integration_limit_reached: `O espaço chegou ao limite de ${INBOUND_INTEGRATION_LIMIT} integrações de entrada. Revogue uma que não usa mais para criar outra.`,
  inbound_integration_removal_pending:
    'A revogação desta integração não terminou. Ela só pode ser revogada de novo.',
  integration_unavailable:
    'Não foi possível falar com o serviço de integrações agora. Tente de novo em instantes.',
};

function isInboundErrorCode(code: string): code is InboundErrorCode {
  return Object.hasOwn(INBOUND_ERROR_MESSAGES, code);
}

/** O `code` do erro, quando o serviço ou o BFF mandou um. */
export function inboundErrorCode(error: ApiError): string | undefined {
  return error.problem?.type;
}

/**
 * A mensagem da tela para uma falha de integração de entrada: 401 vira a sessão expirada, um `code` conhecido vira o
 * texto do painel, e o resto fica com a mensagem geral do cliente.
 */
export function inboundErrorMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return SESSION_EXPIRED_MESSAGE;
  }
  const code = inboundErrorCode(error);
  if (code === undefined || !isInboundErrorCode(code)) {
    return error.message;
  }
  return supportedText({ text: INBOUND_ERROR_MESSAGES[code], error });
}
