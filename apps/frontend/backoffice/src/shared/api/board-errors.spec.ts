import { type ApiError, failed } from './api-result';
import {
  BOARD_ERROR_MESSAGES,
  boardErrorCode,
  boardErrorMessage,
  wipLimitMessage,
} from './board-errors';
import type { ProblemField } from './problem';

interface ErrorParams {
  readonly status: number;
  readonly code?: string;
  readonly fields?: readonly ProblemField[];
}

function serviceError(params: ErrorParams): ApiError {
  const { status, code, fields } = params;
  const problem =
    code === undefined
      ? undefined
      : { type: code, title: 'Mensagem do serviço.', status, fields };
  return failed({ kind: 'unexpected', status, problem }).error;
}

describe('boardErrorMessage', () => {
  it.each([
    ['column_locked', 409],
    ['card_blocked', 409],
    ['attachment_too_large', 413],
    ['precondition_failed', 412],
    ['board_unavailable', 502],
    ['payload_too_large', 413],
    ['card_has_active_run', 409],
    ['task_unavailable', 503],
  ] as const)(
    'mostra o texto do painel para %s, e não o do serviço',
    (code, status) => {
      const message = boardErrorMessage(serviceError({ status, code }));

      expect(message).toBe(BOARD_ERROR_MESSAGES[code]);
      expect(message).not.toBe('Mensagem do serviço.');
    },
  );

  it('junta os campos recusados ao texto do 422 invalid_card_fields', () => {
    const error = serviceError({
      status: 422,
      code: 'invalid_card_fields',
      fields: [
        { name: 'prazo', message: 'Data inválida.' },
        { name: 'valor', message: '' },
      ],
    });

    expect(boardErrorMessage(error)).toBe(
      'Confira os campos do tipo do cartão. prazo: Data inválida.; valor.',
    );
  });

  it('diz que a sessão expirou no 401, mesmo sem corpo', () => {
    expect(boardErrorMessage(serviceError({ status: 401 }))).toBe(
      'Sua sessão expirou. Entre de novo para continuar.',
    );
  });

  it('usa a mensagem padrão do painel para o code desconhecido e para o erro sem code', () => {
    const unknown = serviceError({ status: 409, code: 'novo_code' });
    const network = failed({ kind: 'network' }).error;

    expect(boardErrorMessage(unknown)).toBe(unknown.message);
    expect(boardErrorMessage(network)).toBe(network.message);
  });
});

describe('boardErrorCode', () => {
  it('lê o code do problema e nada sem ele', () => {
    expect(
      boardErrorCode(serviceError({ status: 409, code: 'conflict' })),
    ).toBe('conflict');
    expect(boardErrorCode(failed({ kind: 'timeout' }).error)).toBeUndefined();
  });
});

describe('wipLimitMessage', () => {
  it('diz a ocupação, o limite e onde o cartão continua', () => {
    expect(
      wipLimitMessage({
        columnName: 'Em andamento',
        occupancy: 3,
        limit: 3,
        currentColumnName: 'A fazer',
      }),
    ).toBe(
      'Em andamento está com 3 de 3 cartões. Seu cartão continua em A fazer.',
    );
  });

  it('usa o singular com o limite de um cartão', () => {
    expect(
      wipLimitMessage({
        columnName: 'Revisão',
        occupancy: 1,
        limit: 1,
        currentColumnName: 'A fazer',
      }),
    ).toBe('Revisão está com 1 de 1 cartão. Seu cartão continua em A fazer.');
  });
});
