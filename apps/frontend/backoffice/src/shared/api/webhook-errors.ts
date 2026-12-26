import {
  type ApiError,
  SESSION_EXPIRED_MESSAGE,
  supportedText,
} from './api-result';

/** Os `code` que o serviço `integration` devolve nas rotas de webhook, em `problem.type`. */
export type WebhookErrorCode =
  | 'invalid_input'
  | 'forbidden'
  | 'not_found'
  | 'precondition_failed'
  | 'precondition_required'
  | 'idempotency_key_reused'
  | 'delivery_in_progress'
  | 'webhook_removal_pending'
  | 'webhook_invalid'
  | 'invalid_destination'
  | 'webhook_limit_reached'
  | 'integration_unavailable';

const UNAUTHORIZED = 401;

/** O texto de tela de cada `code`; quem escreve o texto é o painel, e não a mensagem do serviço. */
export const WEBHOOK_ERROR_MESSAGES: Readonly<
  Record<WebhookErrorCode, string>
> = {
  invalid_input:
    'O serviço recusou os dados do webhook. Confira os campos e tente de novo.',
  forbidden:
    'Você não tem permissão para gerenciar as integrações deste espaço.',
  not_found:
    'Este webhook ou esta entrega não está mais no espaço. Recarregue a lista.',
  precondition_failed:
    'Este webhook mudou em outro lugar depois que você o abriu. Recarregue a lista e tente de novo.',
  precondition_required:
    'A mudança não informou a revisão do webhook. Recarregue a lista e tente de novo.',
  idempotency_key_reused:
    'Este pedido conflita com outro já recebido. Recarregue a lista antes de tentar de novo.',
  delivery_in_progress:
    'Esta entrega já está sendo tentada de novo. Recarregue a lista para ver o estado atual.',
  webhook_removal_pending:
    'A remoção deste webhook não terminou. Ele só pode ser excluído de novo.',
  webhook_invalid:
    'O serviço recusou um campo do webhook. Confira o nome, a URL e os eventos.',
  invalid_destination:
    'A URL não é permitida como destino: use uma URL https:// que o serviço aceite.',
  webhook_limit_reached:
    'O espaço chegou ao limite de webhooks. Exclua um que não usa mais para criar outro.',
  integration_unavailable:
    'Não foi possível falar com o serviço de integrações agora. Tente de novo em instantes.',
};

function isWebhookErrorCode(code: string): code is WebhookErrorCode {
  return Object.hasOwn(WEBHOOK_ERROR_MESSAGES, code);
}

/** O `code` do erro, quando o serviço ou o BFF mandou um. */
export function webhookErrorCode(error: ApiError): string | undefined {
  return error.problem?.type;
}

/**
 * A mensagem da tela para uma falha de webhook: 401 vira a sessão expirada, um `code` conhecido vira o texto do painel,
 * e o resto fica com a mensagem geral do cliente.
 */
export function webhookErrorMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return SESSION_EXPIRED_MESSAGE;
  }
  const code = webhookErrorCode(error);
  if (code === undefined || !isWebhookErrorCode(code)) {
    return error.message;
  }
  return supportedText({ text: WEBHOOK_ERROR_MESSAGES[code], error });
}
