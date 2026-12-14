import { API_ERROR_MESSAGES, type ApiError } from './api-result';
import {
  CONNECTION_ERROR_MESSAGES,
  connectionErrorCode,
  connectionErrorMessage,
  connectionFailure,
} from './connection-errors';
import type { ProblemField } from './problem';

interface ErrorOf {
  readonly code?: string;
  /** O texto do serviço; sem ele, o próprio `code`. */
  readonly title?: string;
  readonly status: number;
  readonly fields?: readonly ProblemField[];
}

function errorOf({ code, title, status, fields }: ErrorOf): ApiError {
  return {
    kind: 'invalid',
    message: API_ERROR_MESSAGES.invalid,
    status,
    problem:
      code === undefined
        ? undefined
        : {
            type: code,
            title: title ?? code,
            status,
            ...(fields ? { fields } : {}),
          },
  };
}

describe('connectionErrorMessage', () => {
  it('dá o texto do painel para cada code das rotas de conexão', () => {
    for (const [code, message] of Object.entries(CONNECTION_ERROR_MESSAGES)) {
      expect(connectionErrorMessage(errorOf({ code, status: 400 }))).toBe(
        message,
      );
    }
  });

  it('diz que a sessão expirou no 401, qualquer que seja o code', () => {
    const message = connectionErrorMessage(
      errorOf({ code: 'forbidden', status: 401 }),
    );

    expect(message).toBe('Sua sessão expirou. Entre de novo para continuar.');
  });

  it('cai na mensagem do tipo de falha quando o code não é conhecido ou não veio', () => {
    expect(
      connectionErrorMessage(errorOf({ code: 'outro_codigo', status: 409 })),
    ).toBe(API_ERROR_MESSAGES.invalid);
    expect(connectionErrorMessage(errorOf({ status: 500 }))).toBe(
      API_ERROR_MESSAGES.invalid,
    );
  });

  it('no invalid_input sem fields, acrescenta a mensagem do serviço, que diz qual regra falhou', () => {
    const message = connectionErrorMessage(
      errorOf({
        code: 'invalid_input',
        title: 'O cabeçalho do segredo e o segredo andam juntos.',
        status: 400,
      }),
    );

    expect(message).toBe(
      `${CONNECTION_ERROR_MESSAGES.invalid_input} O cabeçalho do segredo e o segredo andam juntos.`,
    );
  });

  it('só acrescenta a mensagem do serviço ao invalid_input, e não a repete quando ela é o próprio code', () => {
    expect(
      connectionErrorMessage(errorOf({ code: 'invalid_input', status: 400 })),
    ).toBe(CONNECTION_ERROR_MESSAGES.invalid_input);
    expect(
      connectionErrorMessage(
        errorOf({
          code: 'connection_in_use',
          title: 'texto do serviço',
          status: 409,
        }),
      ),
    ).toBe(CONNECTION_ERROR_MESSAGES.connection_in_use);
  });

  it('junta os campos recusados ao texto do code', () => {
    const message = connectionErrorMessage(
      errorOf({
        code: 'invalid_input',
        status: 400,
        fields: [
          { name: 'capacity', message: 'deve ser de 1 a 100' },
          { name: 'name', message: '' },
        ],
      }),
    );

    expect(message).toBe(
      `${CONNECTION_ERROR_MESSAGES.invalid_input} capacity: deve ser de 1 a 100; name.`,
    );
  });
});

describe('connectionErrorMessage: destino recusado', () => {
  const portRefusal = 'O destino da conexão HTTP usa a porta 80 ou a 443.';

  it('acrescenta o motivo do serviço ao texto do invalid_destination, que tem vários motivos', () => {
    const message = connectionErrorMessage(
      errorOf({ code: 'invalid_destination', title: portRefusal, status: 422 }),
    );

    expect(message).toBe(
      `${CONNECTION_ERROR_MESSAGES.invalid_destination} ${portRefusal}`,
    );
  });

  it('não repete o texto quando o serviço só mandou o code', () => {
    const message = connectionErrorMessage(
      errorOf({ code: 'invalid_destination', status: 422 }),
    );

    expect(message).toBe(CONNECTION_ERROR_MESSAGES.invalid_destination);
  });
});

describe('connectionErrorCode', () => {
  it('lê o code do problema, quando há um', () => {
    expect(
      connectionErrorCode(errorOf({ code: 'connection_in_use', status: 409 })),
    ).toBe('connection_in_use');
    expect(connectionErrorCode(errorOf({ status: 500 }))).toBeUndefined();
  });
});

describe('connectionFailure', () => {
  it('leva o motivo de cada campo que o serviço recusou, com o aviso do code sem a lista deles', () => {
    const failure = connectionFailure(
      errorOf({
        code: 'invalid_input',
        status: 400,
        fields: [
          { name: 'capacity', message: 'deve ser de 1 a 100' },
          { name: 'authHeader', message: ' ' },
        ],
      }),
    );

    expect(failure).toEqual({
      message: CONNECTION_ERROR_MESSAGES.invalid_input,
      fieldMessages: {
        capacity: 'deve ser de 1 a 100',
        authHeader: 'Valor recusado pelo serviço.',
      },
    });
  });

  it('põe o destino recusado no campo do destino quando o serviço não lista campos', () => {
    const failure = connectionFailure(
      errorOf({ code: 'invalid_destination', status: 422 }),
    );

    expect(failure.message).toBe(CONNECTION_ERROR_MESSAGES.invalid_destination);
    expect(failure.fieldMessages).toEqual({
      destination: 'Destino inválido para o tipo da conexão.',
    });
  });

  it('leva o motivo do destino ao aviso e continua apontando o campo do destino', () => {
    const failure = connectionFailure(
      errorOf({
        code: 'invalid_destination',
        title: 'A conexão com segredo só aceita destino https://.',
        status: 422,
      }),
    );

    expect(failure.message).toBe(
      `${CONNECTION_ERROR_MESSAGES.invalid_destination} A conexão com segredo só aceita destino https://.`,
    );
    expect(Object.keys(failure.fieldMessages)).toEqual(['destination']);
  });

  it('aponta o campo do segredo quando o serviço o lista em fields', () => {
    const reason =
      'Ao trocar o servidor do destino, informe o segredo de novo ou tire-o.';

    const failure = connectionFailure(
      errorOf({
        code: 'invalid_input',
        status: 400,
        fields: [{ name: 'secret', message: reason }],
      }),
    );

    expect(failure.fieldMessages).toEqual({ secret: reason });
    expect(failure.message).toBe(CONNECTION_ERROR_MESSAGES.invalid_input);
  });

  it('põe o nome repetido no campo do nome', () => {
    const failure = connectionFailure(
      errorOf({ code: 'connection_name_taken', status: 409 }),
    );

    expect(failure.fieldMessages).toEqual({
      name: 'Já existe uma conexão com esse nome.',
    });
  });

  it('não aponta campo nenhum para um erro que não é de campo', () => {
    expect(
      connectionFailure(errorOf({ code: 'connection_in_use', status: 409 }))
        .fieldMessages,
    ).toEqual({});
    expect(
      connectionFailure(errorOf({ code: 'outro_codigo', status: 409 }))
        .fieldMessages,
    ).toEqual({});
    expect(connectionFailure(errorOf({ status: 500 })).fieldMessages).toEqual(
      {},
    );
  });
});
