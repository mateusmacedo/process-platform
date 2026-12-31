import {
  type ApiError,
  SESSION_EXPIRED_MESSAGE,
  supportedText,
} from './api-result';

const UNAUTHORIZED = 401;

export const HAND_WRITTEN_RULE_MESSAGE =
  'Esta regra foi escrita à mão e a assistência não a altera.';

export const ASSISTANCE_DISABLED_MESSAGE =
  'A operação assistida está desligada neste espaço.';

/** O texto de tela de cada `code` recusado pelo serviço `assistance` ou pelo BFF. */
const ERROR_MESSAGES: Readonly<Record<string, string>> = {
  invalid_input: 'O serviço recusou os dados do pedido.',
  forbidden: 'Você não tem permissão para isso neste espaço.',
  not_found: 'Este pedido não está mais no espaço.',
  precondition_failed:
    'Outra pessoa mudou a configuração depois que você a abriu.',
  precondition_required: 'A mudança não informou a revisão da configuração.',
  idempotency_key_reused: 'Este pedido conflita com outro já recebido.',
  assistance_disabled: ASSISTANCE_DISABLED_MESSAGE,
  provider_required: 'Escolha um fornecedor para ligar a operação assistida.',
  spend_limit_reached:
    'O espaço chegou ao limite de gasto do mês com a operação assistida.',
  context_too_large:
    'O processo é grande demais para ser enviado. Selecione uma parte dele.',
  advanced_expression: HAND_WRITTEN_RULE_MESSAGE,
  draft_changed: 'O rascunho mudou. Grave e peça de novo.',
  too_many_suggestions:
    'Você já tem pedidos demais aguardando resposta. Espere um terminar ou cancele.',
  suggestion_slot_busy:
    'Chegaram pedidos demais ao mesmo tempo. Tente de novo em instantes.',
  resolution_conflict: 'Esta sugestão já tem outro desfecho registrado.',
  context_unavailable:
    'Não foi possível ler o que o pedido precisa. Tente de novo.',
  queue_unavailable:
    'Não foi possível enfileirar o pedido agora. Tente de novo em instantes.',
  assistance_unavailable:
    'Não foi possível falar com a operação assistida agora. Tente de novo em instantes.',
};

/** O texto de tela de cada motivo de falha da sugestão. */
const FAILURE_MESSAGES: Readonly<Record<string, string>> = {
  assistance_disabled: 'A operação assistida foi desligada neste espaço.',
  spend_limit_reached: 'O limite de gasto do mês foi atingido.',
  timed_out: 'A resposta demorou mais que o prazo.',
  model_refused: 'O modelo se recusou a responder a este pedido.',
  answer_too_long: 'A resposta passou do tamanho permitido.',
  provider_limited: 'O fornecedor do modelo está limitando os pedidos.',
  provider_unavailable: 'O fornecedor do modelo está fora do ar.',
  provider_error: 'O fornecedor do modelo recusou o pedido.',
  out_of_contract: 'A resposta veio fora do formato esperado.',
  unknown_reference: 'A resposta citou algo que não existe no desenho.',
  unknown_data: 'A resposta citou dados que não existem no processo.',
  out_of_dialect:
    'A regra proposta não pôde ser escrita na linguagem de expressão do processo.',
  unknown_source: 'A resposta citou um trecho que não está no seu texto.',
  out_of_selection: 'A resposta mudou algo fora da seleção.',
  approval_removed: 'A resposta removeria uma aprovação.',
  permission_revoked: 'Sua permissão foi retirada durante o pedido.',
  workspace_deleted: 'O espaço foi excluído durante o pedido.',
  access_unavailable: 'Não foi possível conferir a sua permissão.',
  context_too_large: 'O processo é grande demais para ser enviado.',
  record_too_large: 'A sugestão ficou grande demais para ser gravada.',
};

const UNKNOWN_FAILURE = 'Não foi possível montar a sugestão.';

/** A chave do espaço foi desligada: o serviço invalidou os pedidos abertos e não entrega mais nenhum. */
export function isAssistanceDisabled(error: ApiError): boolean {
  return error.problem?.type === 'assistance_disabled';
}

export function assistanceErrorMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return SESSION_EXPIRED_MESSAGE;
  }
  const code = error.problem?.type;
  if (code === undefined || !Object.hasOwn(ERROR_MESSAGES, code)) {
    return error.message;
  }
  return supportedText({ text: ERROR_MESSAGES[code] as string, error });
}

export function suggestionFailureMessage(failure: string | undefined): string {
  if (failure === undefined || !Object.hasOwn(FAILURE_MESSAGES, failure)) {
    return UNKNOWN_FAILURE;
  }
  return FAILURE_MESSAGES[failure] as string;
}
