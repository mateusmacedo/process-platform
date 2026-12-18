import { describe, expect, it } from 'vitest';
import type { ApiError } from './api-result';
import {
  INBOUND_ERROR_MESSAGES,
  INBOUND_INTEGRATION_LIMIT,
  inboundErrorMessage,
} from './inbound-integration-errors';

function errorOf(status: number, type?: string): ApiError {
  return {
    kind: 'conflict',
    status,
    message: 'Mensagem geral do cliente.',
    problem: type === undefined ? undefined : { type, title: type, status },
  } as ApiError;
}

describe('inboundErrorMessage', () => {
  it('a sessão vencida vira o aviso de entrar de novo', () => {
    expect(inboundErrorMessage(errorOf(401))).toBe(
      'Sua sessão expirou. Entre de novo para continuar.',
    );
  });

  it('um código conhecido vira o texto do painel', () => {
    expect(
      inboundErrorMessage(errorOf(422, 'inbound_integration_limit_reached')),
    ).toBe(INBOUND_ERROR_MESSAGES.inbound_integration_limit_reached);
  });

  it('o texto do limite diz o número de integrações', () => {
    expect(INBOUND_ERROR_MESSAGES.inbound_integration_limit_reached).toContain(
      String(INBOUND_INTEGRATION_LIMIT),
    );
  });

  it('um código desconhecido cai na mensagem geral do cliente', () => {
    expect(inboundErrorMessage(errorOf(500, 'outro_codigo'))).toBe(
      'Mensagem geral do cliente.',
    );
  });

  it('sem código nenhum, vale a mensagem geral', () => {
    expect(inboundErrorMessage(errorOf(500))).toBe(
      'Mensagem geral do cliente.',
    );
  });
});
