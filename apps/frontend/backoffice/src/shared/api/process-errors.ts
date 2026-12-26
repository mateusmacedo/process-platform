import {
  type ApiError,
  SESSION_EXPIRED_MESSAGE,
  supportedText,
} from './api-result';
import type { ProblemField } from './problem';

/** Os `code` que o serviço `process` e o BFF devolvem nas rotas de processo. */
export type ProcessErrorCode =
  | 'invalid_input'
  | 'forbidden'
  | 'not_found'
  | 'conflict'
  | 'name_taken'
  | 'precondition_failed'
  | 'precondition_required'
  | 'invalid_graph'
  | 'revision_already_published'
  | 'idempotency_key_reused'
  | 'unauthenticated'
  | 'payload_too_large'
  | 'process_unavailable';

const UNAUTHORIZED = 401;

/** O texto de tela de cada `code`; quem resolve o texto é o painel, e não a mensagem do serviço. */
export const PROCESS_ERROR_MESSAGES: Readonly<
  Record<ProcessErrorCode, string>
> = {
  invalid_input:
    'O serviço de processos recusou os dados enviados. Confira e tente de novo.',
  forbidden: 'Você não tem permissão para fazer isso neste espaço.',
  not_found:
    'Este processo não está mais no espaço. Ele pode ter sido removido.',
  conflict:
    'O serviço de processos não aceitou a mudança, porque ela não combina com o estado atual.',
  name_taken: 'Já existe um processo com esse nome neste espaço.',
  precondition_failed:
    'Este processo mudou em outro lugar depois que você o abriu.',
  precondition_required:
    'A mudança não informou a revisão em que foi feita. Recarregue o processo e tente de novo.',
  invalid_graph: 'O desenho tem erros. Corrija-os para publicar.',
  revision_already_published:
    'Esta revisão do rascunho já foi publicada como uma versão.',
  idempotency_key_reused:
    'Esta ação já foi enviada com outros dados. Faça a mudança de novo.',
  unauthenticated: SESSION_EXPIRED_MESSAGE,
  payload_too_large: 'O envio passa do tamanho que o painel aceita.',
  process_unavailable:
    'O serviço de processos não respondeu a tempo. Tente de novo em instantes.',
};

function isProcessErrorCode(code: string): code is ProcessErrorCode {
  return Object.hasOwn(PROCESS_ERROR_MESSAGES, code);
}

/** O `code` do erro, quando o serviço ou o BFF mandou um. */
export function processErrorCode(error: ApiError): string | undefined {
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
 * O texto de tela de um erro das rotas de processo: o do `code`, com os campos recusados quando vierem, ou, sem um
 * `code` conhecido, a mensagem padrão do painel para o tipo de falha.
 */
export function processErrorMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return SESSION_EXPIRED_MESSAGE;
  }
  const code = processErrorCode(error);
  if (code === undefined || !isProcessErrorCode(code)) {
    return error.message;
  }
  const message = supportedText({ text: PROCESS_ERROR_MESSAGES[code], error });
  const fields = error.problem?.fields ?? [];
  if (fields.length === 0) {
    return message;
  }
  return `${message} ${describeFields(fields)}`;
}
