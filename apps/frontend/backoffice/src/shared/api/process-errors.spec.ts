import { type ApiError, failed } from './api-result';
import {
  PROCESS_ERROR_MESSAGES,
  processErrorCode,
  processErrorMessage,
} from './process-errors';

function errorOf(params: {
  readonly status: number;
  readonly code?: string;
  readonly fields?: readonly { name: string; message: string }[];
}): ApiError {
  const { status, code, fields } = params;
  const result = failed({
    kind: 'invalid',
    status,
    problem:
      code === undefined
        ? undefined
        : { type: code, title: 'x', status, fields },
  });
  if (result.ok) {
    throw new Error('Falha esperada.');
  }
  return result.error;
}

describe('processErrorMessage', () => {
  it('traduz o code do serviço no texto da tela, e não a mensagem dele', () => {
    const error = errorOf({ status: 409, code: 'name_taken' });

    expect(processErrorMessage(error)).toBe(PROCESS_ERROR_MESSAGES.name_taken);
  });

  it('acrescenta os campos recusados ao texto do code', () => {
    const error = errorOf({
      status: 400,
      code: 'invalid_input',
      fields: [
        { name: 'name', message: 'obrigatório' },
        { name: 'description', message: ' ' },
      ],
    });

    expect(processErrorMessage(error)).toBe(
      `${PROCESS_ERROR_MESSAGES.invalid_input} name: obrigatório; description.`,
    );
  });

  it('diz que a sessão acabou quando o BFF responde 401', () => {
    const error = errorOf({ status: 401, code: 'forbidden' });

    expect(processErrorMessage(error)).toBe(
      'Sua sessão expirou. Entre de novo para continuar.',
    );
  });

  it('cai na mensagem padrão do tipo de falha quando o code não é conhecido', () => {
    const unknown = errorOf({ status: 400, code: 'outro_code' });
    const withoutCode = errorOf({ status: 400 });

    expect(processErrorMessage(unknown)).toBe(unknown.message);
    expect(processErrorMessage(withoutCode)).toBe(withoutCode.message);
  });
});

describe('processErrorCode', () => {
  it('devolve o code do problema, quando há um', () => {
    expect(
      processErrorCode(errorOf({ status: 412, code: 'precondition_failed' })),
    ).toBe('precondition_failed');
    expect(processErrorCode(errorOf({ status: 412 }))).toBeUndefined();
  });
});

describe('processErrorMessage nas recusas do contrato', () => {
  function refusal(code: string, title: string) {
    return failed({
      kind: 'invalid',
      status: 400,
      problem: { type: code, title, status: 400 },
    }).error;
  }

  it('junta o motivo do serviço ao texto do painel', () => {
    expect(
      processErrorMessage(refusal('contract_not_readable', 'Linha 3.')),
    ).toBe('O arquivo não pôde ser lido. Linha 3.');
  });

  it('não repete o título que é o próprio code', () => {
    expect(
      processErrorMessage(
        refusal('contract_not_readable', 'contract_not_readable'),
      ),
    ).toBe('O arquivo não pôde ser lido.');
  });

  it('fica no texto do painel quando o code diz tudo', () => {
    expect(
      processErrorMessage(refusal('contract_without_operations', 'Outro.')),
    ).not.toContain('Outro.');
  });
});
