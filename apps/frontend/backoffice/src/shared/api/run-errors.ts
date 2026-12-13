import type { ApiError } from './api-result';

/** Os `code` que o serviço `run` e o BFF devolvem nas rotas de execuções. */
export type RunErrorCode =
  | 'invalid_input'
  | 'forbidden'
  | 'not_found'
  | 'conflict'
  | 'run_closed'
  | 'run_paused'
  | 'run_not_paused'
  | 'run_is_child'
  | 'activation_not_waiting'
  | 'incident_resolved'
  | 'resolution_not_allowed'
  | 'idempotency_key_reused'
  | 'unauthenticated';

const SESSION_EXPIRED = 'Sua sessão expirou. Entre de novo para continuar.';
const UNAUTHORIZED = 401;
const NOT_FOUND = 404;

/** O texto de tela de cada `code`; quem resolve o texto é o painel, e não a mensagem do serviço. */
export const RUN_ERROR_MESSAGES: Readonly<Record<RunErrorCode, string>> = {
  invalid_input:
    'O serviço de execuções recusou o pedido. Confira e tente de novo.',
  forbidden: 'Você não tem permissão para fazer isso neste espaço.',
  not_found:
    'Esta execução não está no espaço, ou o início dela ainda não chegou.',
  conflict:
    'Outro pedido mudava esta execução ao mesmo tempo. Atualize a tela e tente de novo.',
  run_closed:
    'A execução já foi encerrada ou está em cancelamento: nada mudou.',
  run_paused: 'A execução já está pausada.',
  run_not_paused: 'A execução não está pausada: não há o que retomar.',
  run_is_child:
    'Esta é uma execução filha: pausar e retomar valem na execução mãe, e as filhas acompanham.',
  activation_not_waiting:
    'A etapa não espera mais este evento. Atualize a tela para ver a situação atual.',
  incident_resolved:
    'Esta intervenção já foi resolvida. Atualize a tela para ver a situação atual.',
  resolution_not_allowed:
    'O serviço não permite esta resolução para esta intervenção. Atualize a tela e escolha outra.',
  idempotency_key_reused:
    'Esta ação já foi enviada com outros dados. Faça o pedido de novo.',
  unauthenticated: SESSION_EXPIRED,
};

function isRunErrorCode(code: string): code is RunErrorCode {
  return Object.hasOwn(RUN_ERROR_MESSAGES, code);
}

/** Se a execução não existe ou ainda não começou: o `404` do `GET .../runs/{runId}`. */
export function isRunMissing(error: ApiError): boolean {
  return error.status === NOT_FOUND;
}

/**
 * O texto de tela de um erro das rotas de execuções; sem um `code` conhecido, vale a mensagem padrão do painel para o
 * tipo de falha.
 */
export function runErrorMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return SESSION_EXPIRED;
  }
  const code = error.problem?.type;
  if (code === undefined || !isRunErrorCode(code)) {
    return error.message;
  }
  return RUN_ERROR_MESSAGES[code];
}

const RESOLVE_WHILE_PAUSED =
  'A execução está pausada, ou a pausa foi pedida: retome a execução para resolver a intervenção.';

/**
 * O texto de tela de um erro ao resolver um incidente. Resolver é decisão de pessoa e a pausa a recusa; o texto geral
 * de `run_paused` fala do pedido de pausar, e não deste.
 */
export function incidentErrorMessage(error: ApiError): string {
  if (error.problem?.type === 'run_paused') {
    return RESOLVE_WHILE_PAUSED;
  }
  return runErrorMessage(error);
}
