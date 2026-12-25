import type { ApiError } from './api-result';
import {
  type ProcessErrorCode,
  processErrorCode,
  processErrorMessage,
} from './process-errors';

type PartnerErrorCode =
  | 'partner_in_use'
  | Extract<
      ProcessErrorCode,
      | 'invalid_input'
      | 'not_found'
      | 'conflict'
      | 'precondition_failed'
      | 'precondition_required'
    >;

/**
 * O texto de tela dos `code` que nas rotas de parceiro dizem outra coisa que nas de processo: `conflict` é o nome
 * repetido, e `partner_in_use` só existe nelas. Os demais (permissão, sessão, tamanho e serviço fora do ar) ficam com o
 * texto das rotas de processo.
 */
export const PARTNER_ERROR_MESSAGES: Readonly<
  Record<PartnerErrorCode, string>
> = {
  invalid_input:
    'O serviço recusou os dados do parceiro. Confira os campos e tente de novo.',
  not_found:
    'Este parceiro não está mais no espaço. Ele pode ter sido removido.',
  conflict: 'Já existe um parceiro do mesmo tipo com esse nome neste espaço.',
  partner_in_use:
    'Este parceiro não pode sair, porque versões publicadas de processos o usam.',
  precondition_failed:
    'Este parceiro mudou em outro lugar depois que você o abriu. Feche e abra de novo.',
  precondition_required:
    'A mudança não informou a revisão do parceiro. Recarregue a lista e tente de novo.',
};

const TAKEN_NAME = 'Já existe um parceiro do mesmo tipo com esse nome.';

function isPartnerErrorCode(
  code: string | undefined,
): code is PartnerErrorCode {
  return code !== undefined && Object.hasOwn(PARTNER_ERROR_MESSAGES, code);
}

/**
 * WHY: o `400 invalid_input` do domínio vem só com `code` e `message` em PT-BR; sem a mensagem, a pessoa não saberia
 * qual regra falhou. Sem texto próprio, o título do problema repete o `code`.
 */
function refusedRule(error: ApiError): string {
  const title = error.problem?.title.trim() ?? '';
  return title === processErrorCode(error) ? '' : title;
}

/** O texto de tela de um erro das rotas de parceiro. */
export function partnerErrorMessage(error: ApiError): string {
  const code = processErrorCode(error);
  if (!isPartnerErrorCode(code)) {
    return processErrorMessage(error);
  }
  const message = PARTNER_ERROR_MESSAGES[code];
  if (code !== 'invalid_input') {
    return message;
  }
  return `${message} ${refusedRule(error)}`.trimEnd();
}

/** O parceiro continua no espaço porque uma versão publicada o cita; a tela mostra quais. */
export function isPartnerInUse(error: ApiError): boolean {
  return processErrorCode(error) === 'partner_in_use';
}

/** O motivo que cabe junto do campo do nome, quando foi ele que o serviço recusou. */
export function refusedPartnerName(error: ApiError): string | undefined {
  return processErrorCode(error) === 'conflict' ? TAKEN_NAME : undefined;
}
