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

const ANA = {
  id: 'p-1',
  name: 'Ana',
  email: 'ana@example.com',
  active: true,
};

describe('createAccessApi: pessoas e administradores da plataforma', () => {
  it('cria a pessoa com e-mail e nome e lê a pessoa criada', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ status: 201, body: ANA }),
    );

    const result = await api.createPerson({
      idempotencyKey: 'chave-1',
      email: 'ana@example.com',
      name: 'Ana',
    });

    expect(result).toEqual({ ok: true, value: ANA });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/access/people',
      method: 'POST',
      body: { email: 'ana@example.com', name: 'Ana' },
    });
  });

  it('recusa a pessoa criada sem id', async () => {
    const { api } = apiAnswering(
      apiResponse({ status: 201, body: { name: 'Ana' } }),
    );

    const result = await api.createPerson({
      idempotencyKey: 'chave-1',
      email: 'a@b.co',
      name: 'Ana',
    });

    expect(result).toEqual(failed({ kind: 'unexpected', status: 201 }));
  });

  it('lista quem administra a plataforma', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ body: { items: [ANA] } }),
    );

    const result = await api.platformAdmins();

    expect(result).toEqual({ ok: true, value: [ANA] });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/access/platform-admins',
      method: 'GET',
    });
  });

  it('recusa a lista de administradores fora do formato', async () => {
    const { api } = apiAnswering(apiResponse({ body: [ANA] }));

    expect(await api.platformAdmins()).toEqual(
      failed({ kind: 'unexpected', status: 200 }),
    );
  });

  it('recusa a lista de administradores com um item sem id', async () => {
    const { api } = apiAnswering(
      apiResponse({ body: { items: [ANA, { name: 'Sem id' }] } }),
    );

    expect(await api.platformAdmins()).toEqual(
      failed({ kind: 'unexpected', status: 200 }),
    );
  });

  it('concede a administração por PUT, com o id escapado no caminho', async () => {
    const { api, fetchMock } = apiAnswering(apiResponse({ status: 204 }));

    const result = await api.grantPlatformAdmin({
      personId: 'p/1',
      idempotencyKey: 'chave-1',
    });

    expect(result).toEqual({ ok: true, value: undefined });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/access/platform-admins/p%2F1',
      method: 'PUT',
    });
  });

  it('retira a administração por DELETE', async () => {
    const { api, fetchMock } = apiAnswering(apiResponse({ status: 204 }));

    const result = await api.revokePlatformAdmin({
      personId: 'p-1',
      idempotencyKey: 'chave-1',
    });

    expect(result).toEqual({ ok: true, value: undefined });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/access/platform-admins/p-1',
      method: 'DELETE',
    });
  });

  it.each([
    ['desativa', 'deactivatePerson', 'deactivation'],
    ['reativa', 'reactivatePerson', 'reactivation'],
  ] as const)(
    '%s a pessoa por POST, com o id escapado no caminho',
    async (_acao, method, path) => {
      const { api, fetchMock } = apiAnswering(apiResponse({ status: 204 }));

      const result = await api[method]({
        personId: 'p/1',
        idempotencyKey: 'chave-1',
      });

      expect(result).toEqual({ ok: true, value: undefined });
      expect(lastSent(fetchMock)).toMatchObject({
        url: `/access/people/p%2F1/${path}`,
        method: 'POST',
      });
    },
  );

  it('devolve o código do conflito de quem já estava desativada', async () => {
    const { api } = apiAnswering(
      apiResponse({
        status: 409,
        body: {
          error: {
            code: 'already_inactive',
            message: 'A pessoa já está desativada',
          },
        },
      }),
    );

    const result = await api.deactivatePerson({
      personId: 'p-1',
      idempotencyKey: 'chave-1',
    });

    expect(result.ok).toBe(false);
    if (!result.ok) {
      expect(result.error.problem?.type).toBe('already_inactive');
      expect(accessErrorMessage(result.error)).toBe(
        'A pessoa já está desativada',
      );
    }
  });

  it('devolve o conflito do último administrador com a mensagem do access', async () => {
    const { api } = apiAnswering(
      apiResponse({
        status: 409,
        body: {
          error: {
            code: 'last_platform_admin',
            message: 'Esta é a última pessoa que administra a plataforma',
          },
        },
      }),
    );

    const result = await api.revokePlatformAdmin({
      personId: 'p-1',
      idempotencyKey: 'chave-1',
    });

    expect(result.ok).toBe(false);
    if (!result.ok) {
      expect(result.error.status).toBe(409);
      expect(accessErrorMessage(result.error)).toBe(
        'Esta é a última pessoa que administra a plataforma',
      );
    }
  });

  it('mostra a mensagem do access quando o provedor de identidade está fora do ar', () => {
    const error = failed({
      kind: 'server',
      status: 503,
      problem: {
        type: 'identity_unavailable',
        title: 'O provedor de identidade não respondeu.',
        status: 503,
      },
    }).error;

    expect(accessErrorMessage(error)).toBe(
      'O provedor de identidade não respondeu.',
    );
  });
});
