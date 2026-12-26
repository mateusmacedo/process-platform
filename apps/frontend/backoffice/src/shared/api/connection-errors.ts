import {
  type ApiError,
  SESSION_EXPIRED_MESSAGE,
  supportedText,
} from './api-result';
import type { ProblemField } from './problem';

/** Os `code` que o serviço `process` e o BFF devolvem nas rotas de conexão. */
export type ConnectionErrorCode =
  | 'invalid_input'
  | 'forbidden'
  | 'unauthenticated'
  | 'connection_not_found'
  | 'connection_name_taken'
  | 'connection_in_use'
  | 'invalid_destination'
  | 'conflict'
  | 'precondition_failed'
  | 'precondition_required'
  | 'payload_too_large'
  | 'process_unavailable';

const UNAUTHORIZED = 401;

/** O texto de tela de cada `code`; quem resolve o texto é o painel, e não a mensagem do serviço. */
export const CONNECTION_ERROR_MESSAGES: Readonly<
  Record<ConnectionErrorCode, string>
> = {
  invalid_input:
    'O serviço recusou os dados da conexão. Confira os campos e tente de novo.',
  forbidden:
    'Você não tem permissão para esta operação nas conexões deste espaço.',
  unauthenticated: SESSION_EXPIRED_MESSAGE,
  connection_not_found:
    'Esta conexão não está mais no espaço. Ela pode ter sido removida.',
  connection_name_taken: 'Já existe uma conexão com esse nome neste espaço.',
  connection_in_use:
    'Esta conexão é usada por uma versão publicada de um processo e não pode ser removida.',
  invalid_destination:
    'O destino não vale para o tipo da conexão: em HTTP, use uma URL completa com http:// ou https://; em e-mail, o endereço que recebe as respostas.',
  conflict:
    'Esta conexão foi alterada ao mesmo tempo por outra pessoa. Feche a janela, abra de novo e refaça a mudança.',
  precondition_failed:
    'Esta conexão mudou em outro lugar depois que você a abriu. Feche e abra de novo.',
  precondition_required:
    'A mudança não informou a revisão da conexão. Recarregue a lista e tente de novo.',
  payload_too_large: 'O envio passa do tamanho que o painel aceita.',
  process_unavailable:
    'O serviço de processos não respondeu a tempo. Tente de novo em instantes.',
};

interface FieldRefusal {
  readonly field: string;
  readonly message: string;
}

/** O campo que cada `code` recusa quando o serviço não lista `fields`, com o texto curto que cabe junto dele. */
const REFUSED_FIELD_BY_CODE: Readonly<
  Partial<Record<ConnectionErrorCode, FieldRefusal>>
> = {
  connection_name_taken: {
    field: 'name',
    message: 'Já existe uma conexão com esse nome.',
  },
  invalid_destination: {
    field: 'destination',
    message: 'Destino inválido para o tipo da conexão.',
  },
};

const REFUSED_FIELD_FALLBACK = 'Valor recusado pelo serviço.';

function isConnectionErrorCode(code: string): code is ConnectionErrorCode {
  return Object.hasOwn(CONNECTION_ERROR_MESSAGES, code);
}

/** O `code` do erro, quando o serviço ou o BFF mandou um. */
export function connectionErrorCode(error: ApiError): string | undefined {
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

const CODES_WITH_SERVICE_DETAIL: ReadonlySet<ConnectionErrorCode> = new Set([
  'invalid_input',
  'invalid_destination',
]);

/**
 * WHY: o `400 invalid_input` do domínio vem só com `code` e `message` em PT-BR, sem `fields`, e o `422
 * invalid_destination` tem motivos que o texto do `code` não distingue (porta fora de 80 e 443, segredo com `http://`);
 * sem a mensagem, a pessoa não saberia qual regra falhou.
 */
function serviceDetail(error: ApiError): string {
  const { problem } = error;
  const hasFields = (problem?.fields ?? []).length > 0;
  const title = problem?.title.trim() ?? '';
  const isOwnCode = title === problem?.type;
  return hasFields || isOwnCode ? '' : title;
}

function baseMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return SESSION_EXPIRED_MESSAGE;
  }
  const code = connectionErrorCode(error);
  if (code === undefined || !isConnectionErrorCode(code)) {
    return error.message;
  }
  const message = CONNECTION_ERROR_MESSAGES[code];
  const detail = CODES_WITH_SERVICE_DETAIL.has(code)
    ? serviceDetail(error)
    : '';
  const text = detail === '' ? message : `${message} ${detail}`;
  return supportedText({ text, error });
}

/**
 * O texto de tela de um erro das rotas de conexão: o do `code`, com os campos recusados quando vierem, ou, sem um
 * `code` conhecido, a mensagem padrão do painel para o tipo de falha.
 */
export function connectionErrorMessage(error: ApiError): string {
  const message = baseMessage(error);
  const fields = error.problem?.fields ?? [];
  if (fields.length === 0) {
    return message;
  }
  return `${message} ${describeFields(fields)}`;
}

/** O que o formulário mostra de um erro: o aviso geral e o motivo de cada campo que o serviço recusou. */
export interface ConnectionFailure {
  readonly message: string;
  /** O motivo por nome de campo do formulário (`name`, `destination`, `capacity`, ...). */
  readonly fieldMessages: Readonly<Record<string, string>>;
}

function refusedFieldsOf(error: ApiError): Record<string, string> {
  const refused: Record<string, string> = {};
  for (const field of error.problem?.fields ?? []) {
    const reason = field.message.trim();
    refused[field.name] = reason === '' ? REFUSED_FIELD_FALLBACK : reason;
  }
  if (Object.keys(refused).length > 0) {
    return refused;
  }
  const code = connectionErrorCode(error);
  const byCode =
    code !== undefined && isConnectionErrorCode(code)
      ? REFUSED_FIELD_BY_CODE[code]
      : undefined;
  return byCode === undefined ? {} : { [byCode.field]: byCode.message };
}

/** O erro no formato do formulário: o aviso do `code` sem a lista de campos e o motivo junto de cada campo recusado. */
export function connectionFailure(error: ApiError): ConnectionFailure {
  return {
    message: baseMessage(error),
    fieldMessages: refusedFieldsOf(error),
  };
}
