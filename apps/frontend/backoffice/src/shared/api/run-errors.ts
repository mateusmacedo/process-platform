import {
  type ApiError,
  SESSION_EXPIRED_MESSAGE,
  supportedText,
} from './api-result';

/** Os `code` que o serviço `run` e o BFF devolvem nas rotas de execuções. */
export type RunErrorCode =
  | 'invalid_input'
  | 'field_check_refused'
  | 'too_many_checks'
  | 'too_many_checked_values'
  | 'forbidden'
  | 'not_found'
  | 'conflict'
  | 'run_closed'
  | 'run_paused'
  | 'run_not_paused'
  | 'run_is_child'
  | 'activation_not_waiting'
  | 'migration_in_progress'
  | 'incident_resolved'
  | 'resolution_not_allowed'
  | 'idempotency_key_reused'
  | 'unauthenticated';

const UNAUTHORIZED = 401;
const NOT_FOUND = 404;

/** O texto de tela de cada `code`; quem resolve o texto é o painel, e não a mensagem do serviço. */
export const RUN_ERROR_MESSAGES: Readonly<Record<RunErrorCode, string>> = {
  invalid_input:
    'O serviço de execuções recusou o pedido. Confira e tente de novo.',
  forbidden: 'Você não tem permissão para fazer isso neste espaço.',
  field_check_refused:
    'A conferência por API barrou um ou mais valores, e nada foi gravado.',
  too_many_checks:
    'Muitas conferências seguidas. Espere um minuto e tente de novo. Se a conexão aceita menos conferências por minuto que os valores diferentes enviados, diminua as linhas.',
  too_many_checked_values:
    'Há valores demais para conferir de uma vez: o máximo é de 50 diferentes. Reduza as linhas.',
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
  migration_in_progress:
    'A execução está sendo migrada para outra versão. Espere a migração terminar e atualize a tela.',
  incident_resolved:
    'Esta intervenção já foi resolvida. Atualize a tela para ver a situação atual.',
  resolution_not_allowed:
    'O serviço não permite esta resolução para esta intervenção. Atualize a tela e escolha outra.',
  idempotency_key_reused:
    'Esta ação já foi enviada com outros dados. Faça o pedido de novo.',
  unauthenticated: SESSION_EXPIRED_MESSAGE,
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
    return SESSION_EXPIRED_MESSAGE;
  }
  const code = error.problem?.type;
  if (code === undefined || !isRunErrorCode(code)) {
    return error.message;
  }
  return supportedText({ text: RUN_ERROR_MESSAGES[code], error });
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

/** O que muda no texto quando a recusa é de uma mensagem: os textos gerais falam de um evento e de um pedido qualquer. */
const MESSAGE_REFUSALS: Readonly<Record<string, string>> = {
  invalid_input:
    'O serviço de execuções recusou os dados da mensagem. Confira os valores e tente de novo.',
  activation_not_waiting:
    'A etapa não espera mais esta mensagem. Atualize a tela para ver a situação atual.',
};

/** O que muda no texto quando a recusa é de uma atividade avulsa. */
const AD_HOC_REFUSALS: Readonly<Record<string, string>> = {
  invalid_input:
    'O serviço de execuções recusou a atividade. Confira o nome, o prazo e quem a faz, e tente de novo.',
  run_paused:
    'A execução está pausada, ou a pausa foi pedida: retome a execução para mexer nas atividades avulsas.',
  activation_not_waiting:
    'A atividade já foi concluída ou cancelada. Atualize a tela para ver a situação atual.',
};

/** O texto de tela de um erro ao adicionar ou cancelar uma atividade avulsa. */
export function adHocErrorMessage(error: ApiError): string {
  const refusal = AD_HOC_REFUSALS[error.problem?.type ?? ''];
  return refusal ?? runErrorMessage(error);
}

/** O texto de tela de um erro ao registrar uma mensagem numa etapa que a espera. */
export function messageErrorMessage(error: ApiError): string {
  const refusal = MESSAGE_REFUSALS[error.problem?.type ?? ''];
  return refusal ?? runErrorMessage(error);
}
