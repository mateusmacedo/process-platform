import { type ApiError, SESSION_EXPIRED_MESSAGE } from './api-result';
import {
  assistanceErrorMessage,
  suggestionFailureMessage,
} from './assistance-errors';

function refusal(code: string, status = 409): ApiError {
  return {
    kind: 'unexpected',
    status,
    message: 'mensagem geral',
    problem: { type: code, title: 'texto do serviço', status },
  };
}

describe('assistanceErrorMessage', () => {
  it.each([
    [
      'assistance_disabled',
      'A operação assistida está desligada neste espaço.',
    ],
    [
      'too_many_suggestions',
      'Você já tem pedidos demais aguardando resposta. Espere um terminar ou cancele.',
    ],
    [
      'spend_limit_reached',
      'O espaço chegou ao limite de gasto do mês com a operação assistida.',
    ],
    [
      'suggestion_slot_busy',
      'Chegaram pedidos demais ao mesmo tempo. Tente de novo em instantes.',
    ],
    ['not_found', 'Este pedido não está mais no espaço.'],
    [
      'precondition_failed',
      'Outra pessoa mudou a configuração depois que você a abriu.',
    ],
  ])('dá a %s o texto do painel', (code, text) => {
    expect(assistanceErrorMessage(refusal(code))).toBe(text);
  });

  it('tells that a hand written rule is not changed', () => {
    expect(assistanceErrorMessage(refusal('advanced_expression', 422))).toBe(
      'Esta regra foi escrita à mão e a assistência não a altera.',
    );
  });

  it('mostra a sessão expirada no 401', () => {
    expect(assistanceErrorMessage(refusal('forbidden', 401))).toBe(
      SESSION_EXPIRED_MESSAGE,
    );
  });

  it('mantém a mensagem geral para um code desconhecido', () => {
    expect(assistanceErrorMessage(refusal('outro'))).toBe('mensagem geral');
  });
});

describe('suggestionFailureMessage', () => {
  it('traduz o motivo da falha da sugestão', () => {
    expect(suggestionFailureMessage('timed_out')).toBe(
      'A resposta demorou mais que o prazo.',
    );
  });

  it('explains a rule the expression language refuses', () => {
    expect(suggestionFailureMessage('out_of_dialect')).not.toBe(
      suggestionFailureMessage('novo_motivo'),
    );
  });

  it('dá um texto geral ao motivo desconhecido ou ausente', () => {
    expect(suggestionFailureMessage('novo_motivo')).toBe(
      'Não foi possível montar a sugestão.',
    );
    expect(suggestionFailureMessage(undefined)).toBe(
      'Não foi possível montar a sugestão.',
    );
  });
});
