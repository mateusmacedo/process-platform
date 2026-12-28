import type { ApiError } from './api-result';

/** O `code` da senha fora da regra, cuja mensagem é a do servidor, que diz o que falta. */
export const PASSWORD_RULE_NOT_MET = 'password_rule_not_met';

/** O `code` do passo de definir a senha nova que venceu, foi usado ou não existe. */
export const PASSWORD_STEP_EXPIRED = 'password_step_expired';

const BAD_INPUT =
  'Há um campo preenchido fora do limite. Confira o que digitou e tente de novo.';

const TEXT_BY_CODE: ReadonlyMap<string, string> = new Map([
  [
    'invalid_credentials',
    'Usuário ou senha incorretos. Confira os dois e tente de novo.',
  ],
  [
    'account_inactive',
    'Esta conta está desativada. Fale com quem administra o espaço de trabalho.',
  ],
  [
    'temporary_password_expired',
    'A senha temporária venceu. Peça outra a quem administra o espaço de trabalho.',
  ],
  [
    'password_reset_required',
    'Antes de entrar, é preciso recuperar a senha. Use "Esqueci a senha".',
  ],
  [
    PASSWORD_STEP_EXPIRED,
    'O tempo deste passo acabou. Se você já definiu a senha nova, entre com ela; se não, entre de novo com a senha temporária.',
  ],
  [
    'invalid_reset_code',
    'O código não confere. Confira o e-mail ou peça um novo código.',
  ],
  ['reset_code_expired', 'O código venceu. Peça um novo código.'],
  [
    'too_many_attempts',
    'Houve tentativas demais. Espere alguns minutos antes de tentar de novo.',
  ],
  [
    'identity_unavailable',
    'O serviço de identidade não respondeu. Tente de novo em instantes.',
  ],
  [
    'forbidden',
    'O pedido foi recusado. Abra o painel pelo endereço oficial e tente de novo.',
  ],
  ['invalid_input', BAD_INPUT],
  ['payload_too_large', BAD_INPUT],
  [
    'not_found',
    'A forma de entrar mudou neste ambiente. Recarregue a página e tente de novo.',
  ],
]);

const UNKNOWN_OUTCOME =
  'Não sabemos se a senha foi trocada. Tente entrar com a senha nova e, se não der, recomece.';

/** Se o contrato tem um texto de tela para o `code`: o do painel ou, na regra da senha, o do servidor. */
export function hasSignInText(code: string): boolean {
  return code === PASSWORD_RULE_NOT_MET || TEXT_BY_CODE.has(code);
}

/**
 * WHY: a troca não tem volta. Sem resposta, com falha do servidor ou com um sucesso ilegível, a senha nova pode já
 * estar valendo; só a recusa (`4xx`) garante que não trocou.
 */
export function passwordMayHaveChanged(error: ApiError): boolean {
  const { status } = error;
  return status === undefined || status < 300 || status >= 500;
}

/** O texto de tela de uma troca de senha que falhou. */
export function passwordChangeMessage(error: ApiError): string {
  return passwordMayHaveChanged(error)
    ? UNKNOWN_OUTCOME
    : signInErrorMessage(error);
}

/** O texto de tela de uma recusa ao entrar ou ao recuperar a senha. */
export function signInErrorMessage(error: ApiError): string {
  const code = error.problem?.type ?? '';
  if (code === PASSWORD_RULE_NOT_MET && error.problem !== undefined) {
    return error.problem.title;
  }
  return TEXT_BY_CODE.get(code) ?? error.message;
}
