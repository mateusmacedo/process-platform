import { accessErrorMessage, createAccessApi } from './access-api';
import { createHttpClient } from './http-client';

const PANEL_TEXT =
  'Não foi possível conferir suas permissões agora. Tente de novo em instantes.';
const SERVER_TEXT = 'access did not answer in time';

async function refusedMe() {
  const fetchMock = vi.fn<typeof fetch>(
    async () =>
      new Response(
        JSON.stringify({
          error: { code: 'access_unavailable', message: SERVER_TEXT },
        }),
        { status: 503, headers: { 'Content-Type': 'application/json' } },
      ),
  );
  const api = createAccessApi(
    createHttpClient({ baseUrl: '', fetch: fetchMock }),
  );
  const result = await api.me();
  if (result.ok) {
    throw new Error('o 503 devia chegar como falha');
  }
  return result.error;
}

describe('accessApi: o access sem resposta', () => {
  it('mostra o texto do painel, e não o do servidor nem o genérico', async () => {
    const error = await refusedMe();

    expect(accessErrorMessage(error)).toBe(PANEL_TEXT);
  });
});
