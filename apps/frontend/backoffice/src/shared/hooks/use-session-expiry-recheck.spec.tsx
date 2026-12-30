import { renderHook } from '@testing-library/react';

import { createPanelApi } from '@/shared/api/panel-api';

import { useSessionExpiryRecheck } from './use-session-expiry-recheck';

const MINUTE_MS = 60_000;

/** Uma leitura pela API do painel de verdade, sobre um BFF simulado que responde `401`. */
async function expire(): Promise<void> {
  const api = createPanelApi({
    fetch: async () => new Response('{}', { status: 401 }),
  });
  await api.board.listBoards({ workspaceId: 'w-1' });
}

function renderRecheck() {
  const recheck = vi.fn();
  renderHook(() => useSessionExpiryRecheck(recheck));
  return recheck;
}

describe('useSessionExpiryRecheck', () => {
  beforeEach(() => {
    window.sessionStorage.clear();
    vi.useFakeTimers({ toFake: ['Date'] });
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('vários 401 em menos de um minuto releem a sessão uma vez só', async () => {
    const recheck = renderRecheck();

    await expire();
    await expire();
    vi.setSystemTime(Date.now() + MINUTE_MS - 1);
    await expire();

    expect(recheck).toHaveBeenCalledTimes(1);
  });

  it('passado um minuto, outro 401 relê de novo', async () => {
    const recheck = renderRecheck();

    await expire();
    vi.setSystemTime(Date.now() + MINUTE_MS);
    await expire();

    expect(recheck).toHaveBeenCalledTimes(2);
  });
});
