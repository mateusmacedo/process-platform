import { boardErrorMessage } from './board-errors';
import { connectionErrorMessage } from './connection-errors';
import { inboundErrorMessage } from './inbound-integration-errors';
import { createPanelApi } from './panel-api';
import { processErrorMessage } from './process-errors';
import { runErrorMessage } from './run-errors';
import { taskErrorMessage } from './task-errors';
import { webhookErrorMessage } from './webhook-errors';

const UNAVAILABLE_TEXT =
  'Não foi possível conferir suas permissões agora. Tente de novo em instantes.';

interface Refusal {
  readonly status: number;
  readonly code: string;
  readonly message: string;
}

async function errorAnsweredWith({ status, code, message }: Refusal) {
  const api = createPanelApi({
    fetch: vi.fn<typeof fetch>(
      async () =>
        new Response(JSON.stringify({ error: { code, message } }), {
          status,
          headers: { 'Content-Type': 'application/json' },
        }),
    ),
  });
  const result = await api.board.listBoards({ workspaceId: 'w-1' });
  if (result.ok) {
    throw new Error('a recusa chegou como sucesso');
  }
  return result.error;
}

const MESSAGES = {
  board: boardErrorMessage,
  connection: connectionErrorMessage,
  inbound: inboundErrorMessage,
  process: processErrorMessage,
  run: runErrorMessage,
  task: taskErrorMessage,
  webhook: webhookErrorMessage,
};

describe('API do painel: as recusas do acesso', () => {
  it.each(Object.entries(MESSAGES))(
    '503 access_unavailable mostra o texto do acesso nas telas de %s',
    async (_screen, messageOf) => {
      const error = await errorAnsweredWith({
        status: 503,
        code: 'access_unavailable',
        message: 'texto do servidor',
      });

      expect(messageOf(error)).toBe(UNAVAILABLE_TEXT);
    },
  );

  it.each(Object.entries(MESSAGES))(
    '403 person_inactive mostra a mensagem do servidor nas telas de %s',
    async (_screen, messageOf) => {
      const error = await errorAnsweredWith({
        status: 403,
        code: 'person_inactive',
        message: 'Seu acesso está desativado',
      });

      expect(messageOf(error)).toBe('Seu acesso está desativado');
    },
  );
});
