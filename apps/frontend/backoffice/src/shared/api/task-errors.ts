import {
  type ApiError,
  SESSION_EXPIRED_MESSAGE,
  supportedText,
} from './api-result';

/** Os `code` que o serviço `task` e o BFF devolvem nas rotas de tarefas. */
export type TaskErrorCode =
  | 'invalid_input'
  | 'file_type_not_accepted'
  | 'file_too_large'
  | 'too_many_files'
  | 'forbidden'
  | 'not_eligible'
  | 'not_assignee'
  | 'not_found'
  | 'conflict'
  | 'precondition_failed'
  | 'task_closed'
  | 'task_superseded'
  | 'task_expired'
  | 'task_already_claimed'
  | 'run_paused'
  | 'field_check_refused'
  | 'field_check_unavailable'
  | 'too_many_checks'
  | 'too_many_checked_values'
  | 'idempotency_key_reused'
  | 'assignee_not_member'
  | 'unauthenticated';

const UNAUTHORIZED = 401;

/** O texto de tela de cada `code`; quem resolve o texto é o painel, e não a mensagem do serviço. */
export const TASK_ERROR_MESSAGES: Readonly<Record<TaskErrorCode, string>> = {
  invalid_input: 'A etapa não aceitou a decisão. Confira e tente de novo.',
  file_type_not_accepted: 'Este campo não aceita este tipo de arquivo.',
  file_too_large: 'O arquivo é maior do que o campo aceita.',
  too_many_files:
    'Esta tarefa já recebeu arquivos demais (limite de 50 envios).',
  forbidden: 'Você não tem permissão para fazer isso neste espaço.',
  not_eligible:
    'Esta tarefa é de outra pessoa, ou de um papel, grupo, cargo ou unidade de que você não faz parte neste espaço.',
  not_assignee:
    'Esta tarefa está com outra pessoa, ou é de um papel, grupo, cargo ou unidade de que você não faz parte. Atualize a lista para ver quem responde por ela.',
  not_found: 'Esta tarefa não está mais no espaço.',
  conflict:
    'Outra pessoa mexeu nesta tarefa ao mesmo tempo. Atualize a lista e tente de novo.',
  precondition_failed:
    'Esta tarefa foi alterada por outra pessoa depois que você a abriu. Confira o valor atual e tente de novo.',
  task_closed:
    'Esta tarefa já foi decidida ou fechada. Atualize a lista para ver as abertas.',
  task_superseded:
    'O processo seguiu sem esta tarefa: ela foi superada e não aceita mais ação.',
  task_expired:
    'O prazo desta tarefa venceu: o processo segue pelo caminho de vencimento.',
  task_already_claimed:
    'Outra pessoa assumiu esta tarefa antes. Atualize a lista para ver quem está com ela.',
  run_paused:
    'A execução do processo está pausada: a tarefa só aceita decisão depois da retomada.',
  field_check_refused: 'A API recusou um dos valores.',
  field_check_unavailable:
    'A API que confere um dos valores não respondeu. Tente de novo daqui a pouco.',
  too_many_checks:
    'Muitas conferências seguidas. Espere um minuto e tente de novo. Se a conexão aceita menos conferências por minuto que os valores diferentes enviados, diminua as linhas.',
  too_many_checked_values:
    'Há valores demais para conferir de uma vez: o máximo é de 50 diferentes. Reduza as linhas.',
  idempotency_key_reused:
    'Esta ação já foi enviada com outros dados. Faça a decisão de novo.',
  assignee_not_member:
    'Uma das pessoas escolhidas não participa mais deste espaço. Tire-a da escolha e tente de novo.',
  unauthenticated: SESSION_EXPIRED_MESSAGE,
};

function isTaskErrorCode(code: string): code is TaskErrorCode {
  return Object.hasOwn(TASK_ERROR_MESSAGES, code);
}

const UPLOAD_MESSAGES: Readonly<Partial<Record<string, string>>> = {
  conflict: 'Não foi possível guardar o arquivo agora.',
  idempotency_key_reused:
    'Este envio já foi usado com outro arquivo. Escolha o arquivo de novo.',
};

/** O texto de um erro no envio de um arquivo, onde o da decisão não cabe. */
export function uploadErrorMessage(error: ApiError): string {
  return UPLOAD_MESSAGES[error.problem?.type ?? ''] ?? taskErrorMessage(error);
}

/** O id de cada pessoa que o `task` recusou como candidata, por não participar do espaço; vazio nos outros erros. */
export function refusedPeopleOf(error: ApiError): readonly string[] {
  if (error.problem?.type !== 'assignee_not_member') {
    return [];
  }
  return (error.problem.fields ?? []).map((field) => field.name);
}

/**
 * O texto de tela de um erro das rotas de tarefas. No `invalid_input` da decisão, o serviço explica o que falta na
 * etapa ("Preencha o campo Valor."), e essa explicação, já em PT-BR, vem junto; sem um `code` conhecido, vale a
 * mensagem padrão do painel para o tipo de falha.
 */
export function taskErrorMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return SESSION_EXPIRED_MESSAGE;
  }
  const code = error.problem?.type;
  if (code === undefined || !isTaskErrorCode(code)) {
    return error.message;
  }
  const message = TASK_ERROR_MESSAGES[code];
  const reason = error.problem?.title;
  if (code === 'invalid_input' && reason && reason !== code) {
    return `${message} ${reason}`;
  }
  return supportedText({ text: message, error });
}
