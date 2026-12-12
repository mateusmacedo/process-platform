import type { ApiError } from './api-result';

/** Os `code` que o serviço `task` e o BFF devolvem nas rotas de tarefas. */
export type TaskErrorCode =
  | 'invalid_input'
  | 'forbidden'
  | 'not_eligible'
  | 'not_assignee'
  | 'not_found'
  | 'conflict'
  | 'task_closed'
  | 'task_superseded'
  | 'task_expired'
  | 'task_already_claimed'
  | 'run_paused'
  | 'idempotency_key_reused'
  | 'assignee_not_member'
  | 'unauthenticated';

const SESSION_EXPIRED = 'Sua sessão expirou. Entre de novo para continuar.';
const UNAUTHORIZED = 401;

/** O texto de tela de cada `code`; quem resolve o texto é o painel, e não a mensagem do serviço. */
export const TASK_ERROR_MESSAGES: Readonly<Record<TaskErrorCode, string>> = {
  invalid_input: 'A etapa não aceitou a decisão. Confira e tente de novo.',
  forbidden: 'Você não tem permissão para fazer isso neste espaço.',
  not_eligible:
    'Esta tarefa é de outra pessoa ou de um papel que você não tem neste espaço.',
  not_assignee:
    'Esta tarefa está com outra pessoa, ou não é sua. Atualize a lista para ver quem responde por ela.',
  not_found: 'Esta tarefa não está mais no espaço.',
  conflict:
    'Outra pessoa mexeu nesta tarefa ao mesmo tempo. Atualize a lista e tente de novo.',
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
  idempotency_key_reused:
    'Esta ação já foi enviada com outros dados. Faça a decisão de novo.',
  assignee_not_member:
    'A pessoa escolhida não participa deste espaço. Escolha outra pessoa ou um papel.',
  unauthenticated: SESSION_EXPIRED,
};

function isTaskErrorCode(code: string): code is TaskErrorCode {
  return Object.hasOwn(TASK_ERROR_MESSAGES, code);
}

/**
 * O texto de tela de um erro das rotas de tarefas. No `invalid_input` da decisão, o serviço explica o que falta na
 * etapa ("Preencha o campo Valor."), e essa explicação, já em PT-BR, vem junto; sem um `code` conhecido, vale a
 * mensagem padrão do painel para o tipo de falha.
 */
export function taskErrorMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return SESSION_EXPIRED;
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
  return message;
}
