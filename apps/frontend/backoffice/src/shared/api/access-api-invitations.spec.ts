import { accessErrorMessage, createAccessApi } from './access-api';
import { failed } from './api-result';
import { apiResponse, sentRequest } from './api-test-kit';
import { createHttpClient } from './http-client';

function apiAnswering(response: Response) {
  const fetchMock = vi.fn(async () => response);
  const api = createAccessApi(
    createHttpClient({ baseUrl: '', fetch: fetchMock }),
  );
  return { api, fetchMock };
}

function lastSent(fetchMock: ReturnType<typeof vi.fn>) {
  return sentRequest(fetchMock.mock.calls.at(-1) as Parameters<typeof fetch>);
}

const INVITATION = {
  workspaceId: 'w 1',
  email: 'bia@example.com',
  name: 'Bia',
  roleId: 'r-1',
};

const PENDING_MEMBER = {
  personId: 'p-9',
  name: 'Bia',
  email: 'bia@example.com',
  roles: ['r-1'],
  status: 'pending',
  invitedAt: '2026-12-17T10:00:00Z',
  revision: 1,
};

describe('createAccessApi: convite', () => {
  it('convida pela rota do espaço e lê o membro pendente', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ status: 201, body: PENDING_MEMBER }),
    );

    const result = await api.inviteMember({
      ...INVITATION,
      idempotencyKey: 'chave-1',
    });

    expect(result).toEqual({
      ok: true,
      value: {
        personId: 'p-9',
        name: 'Bia',
        email: 'bia@example.com',
        roles: ['r-1'],
        status: 'pending',
        groups: [],
        attributes: {},
        revision: 1,
      },
    });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/access/workspaces/w%201/invitations',
      method: 'POST',
      body: { email: 'bia@example.com', name: 'Bia', roleId: 'r-1' },
    });
  });

  it('recusa o membro devolvido sem id', async () => {
    const { api } = apiAnswering(
      apiResponse({ status: 201, body: { roles: [] } }),
    );

    const result = await api.inviteMember({
      ...INVITATION,
      idempotencyKey: 'chave-1',
    });

    expect(result).toEqual(failed({ kind: 'unexpected', status: 201 }));
  });

  it.each([
    [409, 'already_member', 'A pessoa já participa deste workspace'],
    [409, 'identity_exists', 'A pessoa já existe no provedor de identidade.'],
    [503, 'identity_unavailable', 'O provedor de identidade não respondeu.'],
  ])(
    'mostra a mensagem do access no erro %s %s',
    async (status, code, title) => {
      const { api } = apiAnswering(
        apiResponse({
          status,
          body: { error: { code, message: title } },
        }),
      );

      const result = await api.inviteMember({
        ...INVITATION,
        idempotencyKey: 'chave-1',
      });

      expect(result.ok).toBe(false);
      if (!result.ok) {
        expect(accessErrorMessage(result.error)).toBe(title);
      }
    },
  );
});
