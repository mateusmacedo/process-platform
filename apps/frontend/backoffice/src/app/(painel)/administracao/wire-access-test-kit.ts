import { fireEvent, waitFor } from '@testing-library/react';

import { createAccessApi } from '@/shared/api/access-api';
import { createHttpClient } from '@/shared/api/http-client';

import { fakeAccessApi } from './access-test-kit';

export const ACCESS_UNAVAILABLE_TEXT =
  'Não foi possível conferir suas permissões agora. Tente de novo em instantes.';

type FakeOverrides = Parameters<typeof fakeAccessApi>[0];

function unavailable(): Response {
  return new Response(
    JSON.stringify({
      error: {
        code: 'access_unavailable',
        message: ACCESS_UNAVAILABLE_TEXT,
      },
    }),
    { status: 503, headers: { 'Content-Type': 'application/json' } },
  );
}

/**
 * A administração com as leituras do falso e as gravações indo até o `fetch`, que sempre responde `503`: o que se
 * confere é o cabeçalho que sai no pedido.
 */
export function accessWithFailingWrites(overrides: FakeOverrides = {}) {
  const fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(unavailable()));
  const wire = createAccessApi(
    createHttpClient({ baseUrl: '', fetch: fetchMock }),
  );
  const api = fakeAccessApi({
    createPerson: wire.createPerson,
    grantPlatformAdmin: wire.grantPlatformAdmin,
    revokePlatformAdmin: wire.revokePlatformAdmin,
    deactivatePerson: wire.deactivatePerson,
    reactivatePerson: wire.reactivatePerson,
    createWorkspace: wire.createWorkspace,
    renameWorkspace: wire.renameWorkspace,
    deleteWorkspace: wire.deleteWorkspace,
    createRole: wire.createRole,
    updateRole: wire.updateRole,
    deleteRole: wire.deleteRole,
    assignMember: wire.assignMember,
    removeMember: wire.removeMember,
    inviteMember: wire.inviteMember,
    createGroup: wire.createGroup,
    updateGroup: wire.updateGroup,
    deleteGroup: wire.deleteGroup,
    changeMemberAttributes: wire.changeMemberAttributes,
    ...overrides,
  });
  const sentKeys = () =>
    fetchMock.mock.calls.map(([, init]) =>
      new Headers(init?.headers).get('Idempotency-Key'),
    );
  return { api, sentKeys };
}

interface Retry {
  /** O botão que confirma a ação, buscado de novo a cada uso. */
  readonly button: () => HTMLElement;
  readonly sentKeys: () => readonly (string | null)[];
}

/** Uma chave preenchida: `null` ou vazio é pedido que saiu sem `Idempotency-Key`. */
export const SOME_KEY: unknown = expect.stringMatching(/./);

/** Confirma, espera a falha, confirma de novo e devolve a chave de cada um dos dois pedidos. */
export async function keysSentByRetry({
  button,
  sentKeys,
}: Retry): Promise<readonly (string | null)[]> {
  fireEvent.click(button());
  await waitFor(() => expect(sentKeys()).toHaveLength(1));
  await waitFor(() => expect(button().hasAttribute('disabled')).toBe(false));
  fireEvent.click(button());
  await waitFor(() => expect(sentKeys()).toHaveLength(2));
  return sentKeys();
}
