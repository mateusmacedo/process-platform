import { type ApiError, failed } from './api-result';
import { BOARD_ERROR_MESSAGES, boardErrorMessage } from './board-errors';
import {
  CONNECTION_ERROR_MESSAGES,
  connectionErrorMessage,
} from './connection-errors';
import {
  INBOUND_ERROR_MESSAGES,
  inboundErrorMessage,
} from './inbound-integration-errors';
import { PROCESS_ERROR_MESSAGES, processErrorMessage } from './process-errors';
import { TASK_ERROR_MESSAGES, taskErrorMessage } from './task-errors';
import { WEBHOOK_ERROR_MESSAGES, webhookErrorMessage } from './webhook-errors';

interface ServiceFailure {
  readonly code: string;
  readonly status: number;
}

function serviceFailure({ code, status }: ServiceFailure): ApiError {
  const problem = { type: code, title: 'Mensagem do serviço.', status };
  return failed({ kind: 'server', status, problem, requestId: 'r-1' }).error;
}

describe('texto por código, na falha do servidor', () => {
  it.each([
    [
      'board_unavailable',
      boardErrorMessage,
      BOARD_ERROR_MESSAGES.board_unavailable,
    ],
    [
      'process_unavailable',
      processErrorMessage,
      PROCESS_ERROR_MESSAGES.process_unavailable,
    ],
    [
      'process_unavailable',
      connectionErrorMessage,
      CONNECTION_ERROR_MESSAGES.process_unavailable,
    ],
    [
      'field_check_unavailable',
      taskErrorMessage,
      TASK_ERROR_MESSAGES.field_check_unavailable,
    ],
    [
      'integration_unavailable',
      webhookErrorMessage,
      WEBHOOK_ERROR_MESSAGES.integration_unavailable,
    ],
    [
      'integration_unavailable',
      inboundErrorMessage,
      INBOUND_ERROR_MESSAGES.integration_unavailable,
    ],
  ])('leva o código do atendimento em %s', (code, messageOf, text) => {
    expect(messageOf(serviceFailure({ code, status: 502 }))).toBe(
      `${text} Código do atendimento: r-1`,
    );
  });

  it('fica sem o código do atendimento na recusa', () => {
    expect(
      boardErrorMessage(serviceFailure({ code: 'card_blocked', status: 409 })),
    ).toBe(BOARD_ERROR_MESSAGES.card_blocked);
  });
});
