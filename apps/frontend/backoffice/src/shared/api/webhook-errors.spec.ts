import { describe, expect, it } from 'vitest';
import { failed } from './api-result';
import { webhookErrorCode, webhookErrorMessage } from './webhook-errors';

function failure(status: number, type?: string) {
  const error = failed({
    kind: status === 409 || status === 412 ? 'conflict' : 'invalid',
    status,
    problem: type === undefined ? undefined : { type, title: type, status },
  }).error;
  return error;
}

describe('mensagens de erro dos webhooks', () => {
  it('traduz o código conhecido para o texto do painel', () => {
    expect(webhookErrorMessage(failure(409, 'webhook_removal_pending'))).toBe(
      'A remoção deste webhook não terminou. Ele só pode ser excluído de novo.',
    );
    expect(webhookErrorMessage(failure(502, 'integration_unavailable'))).toBe(
      'Não foi possível falar com o serviço de integrações agora. Tente de novo em instantes.',
    );
  });

  it('mostra a sessão expirada no 401, sem olhar o código', () => {
    expect(webhookErrorMessage(failure(401, 'unauthenticated'))).toBe(
      'Sua sessão expirou. Entre de novo para continuar.',
    );
  });

  it('cai na mensagem geral quando o código não é conhecido ou não existe', () => {
    const unknown = failure(500, 'codigo_novo');
    expect(webhookErrorMessage(unknown)).toBe(unknown.message);
    const bare = failure(500);
    expect(webhookErrorCode(bare)).toBeUndefined();
    expect(webhookErrorMessage(bare)).toBe(bare.message);
  });
});
