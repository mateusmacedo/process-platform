import {
  type ApiError,
  failed,
  kindOfStatus,
  SESSION_EXPIRED_MESSAGE,
} from './api-result';
import {
  isPartnerInUse,
  PARTNER_ERROR_MESSAGES,
  partnerErrorMessage,
  refusedPartnerName,
} from './partner-errors';
import { PROCESS_ERROR_MESSAGES } from './process-errors';

interface RefusalParams {
  readonly status: number;
  readonly code: string;
  readonly title?: string;
}

function errorOf({ status, code, title = code }: RefusalParams): ApiError {
  return failed({
    kind: kindOfStatus(status),
    status,
    problem: { type: code, title, status },
  }).error;
}

describe('partnerErrorMessage', () => {
  it.each([
    [404, 'not_found', PARTNER_ERROR_MESSAGES.not_found],
    [409, 'conflict', PARTNER_ERROR_MESSAGES.conflict],
    [409, 'partner_in_use', PARTNER_ERROR_MESSAGES.partner_in_use],
    [412, 'precondition_failed', PARTNER_ERROR_MESSAGES.precondition_failed],
    [
      428,
      'precondition_required',
      PARTNER_ERROR_MESSAGES.precondition_required,
    ],
  ])('no %i %s, usa o texto dos parceiros', (status, code, message) => {
    expect(partnerErrorMessage(errorOf({ status, code }))).toBe(message);
  });

  it.each([
    [403, 'forbidden', PROCESS_ERROR_MESSAGES.forbidden],
    [502, 'process_unavailable', PROCESS_ERROR_MESSAGES.process_unavailable],
    [401, 'unauthenticated', SESSION_EXPIRED_MESSAGE],
  ])(
    'no %i %s, fica com o texto das rotas de processo',
    (status, code, message) => {
      expect(partnerErrorMessage(errorOf({ status, code }))).toBe(message);
    },
  );

  it('junta à entrada recusada a regra que o serviço descreveu', () => {
    const error = errorOf({
      status: 400,
      code: 'invalid_input',
      title: 'O nome do parceiro tem no máximo 80 caracteres.',
    });

    expect(partnerErrorMessage(error)).toBe(
      `${PARTNER_ERROR_MESSAGES.invalid_input} O nome do parceiro tem no máximo 80 caracteres.`,
    );
  });

  it('não repete o code quando o serviço não descreveu a regra', () => {
    const error = errorOf({ status: 400, code: 'invalid_input' });

    expect(partnerErrorMessage(error)).toBe(
      PARTNER_ERROR_MESSAGES.invalid_input,
    );
  });

  it('sem code, fica com a mensagem padrão do tipo de falha', () => {
    const { error } = failed({ kind: 'network' });

    expect(partnerErrorMessage(error)).toBe(error.message);
  });
});

describe('isPartnerInUse', () => {
  it('separa o parceiro em uso do nome repetido, que têm o mesmo status', () => {
    expect(
      isPartnerInUse(errorOf({ status: 409, code: 'partner_in_use' })),
    ).toBe(true);
    expect(isPartnerInUse(errorOf({ status: 409, code: 'conflict' }))).toBe(
      false,
    );
  });
});

describe('refusedPartnerName', () => {
  it('diz o motivo junto do nome só quando ele está repetido', () => {
    expect(refusedPartnerName(errorOf({ status: 409, code: 'conflict' }))).toBe(
      'Já existe um parceiro do mesmo tipo com esse nome.',
    );
    expect(
      refusedPartnerName(errorOf({ status: 400, code: 'invalid_input' })),
    ).toBeUndefined();
  });
});
