import { renderHook } from '@testing-library/react';

import { createPanelApi } from '@/shared/api/panel-api';

import { useForbiddenRecheck } from './use-forbidden-recheck';

interface Refusal {
  readonly workspaceId: string;
  readonly status?: number;
}

/** Uma leitura pela API do painel de verdade, sobre um BFF simulado que responde com o status dado. */
async function refuse({ workspaceId, status = 403 }: Refusal): Promise<void> {
  const api = createPanelApi({
    fetch: async () => new Response('{}', { status }),
  });
  await api.board.listBoards({ workspaceId });
}

function renderRecheck(workspaceId: string | undefined) {
  const recheck = vi.fn();
  const view = renderHook(
    (id: string | undefined) =>
      useForbiddenRecheck({ workspaceId: id, recheck }),
    { initialProps: workspaceId },
  );
  return { ...view, recheck };
}

describe('useForbiddenRecheck', () => {
  beforeEach(() => window.sessionStorage.clear());

  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  it('relê a sessão quando o espaço ativo recusa o acesso', async () => {
    const { recheck } = renderRecheck('w 1');

    await refuse({ workspaceId: 'w 1' });

    expect(recheck).toHaveBeenCalledTimes(1);
  });

  it('não relê pela recusa de outro espaço nem por outro status', async () => {
    const { recheck } = renderRecheck('w-1');

    await refuse({ workspaceId: 'w-2' });
    await refuse({ workspaceId: 'w-1', status: 500 });

    expect(recheck).not.toHaveBeenCalled();
  });

  it('várias recusas em menos de um minuto releem uma vez só', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    const { recheck } = renderRecheck('w-1');

    await refuse({ workspaceId: 'w-1' });
    await refuse({ workspaceId: 'w-1' });
    vi.advanceTimersByTime(59_999);
    await refuse({ workspaceId: 'w-1' });
    expect(recheck).toHaveBeenCalledTimes(1);

    vi.advanceTimersByTime(1);
    await refuse({ workspaceId: 'w-1' });

    expect(recheck).toHaveBeenCalledTimes(2);
  });

  it('o limite é de cada espaço: perder o seguinte também é percebido', async () => {
    const { recheck, rerender } = renderRecheck('w-1');
    await refuse({ workspaceId: 'w-1' });

    rerender('w-2');
    await refuse({ workspaceId: 'w-2' });

    expect(recheck).toHaveBeenCalledTimes(2);
  });

  it('sem espaço ativo ou depois de desmontar, não relê', async () => {
    const without = renderRecheck(undefined);
    const gone = renderRecheck('w-1');
    gone.unmount();

    await refuse({ workspaceId: 'w-1' });

    expect(without.recheck).not.toHaveBeenCalled();
    expect(gone.recheck).not.toHaveBeenCalled();
  });

  it('com o armazenamento bloqueado, o 403 continua chegando como valor', async () => {
    const blocked = () => {
      throw new DOMException('bloqueado', 'SecurityError');
    };
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(blocked);
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(blocked);
    renderRecheck('w-1');
    const api = createPanelApi({
      fetch: async () => new Response('{}', { status: 403 }),
    });

    await expect(
      api.board.listBoards({ workspaceId: 'w-1' }),
    ).resolves.toMatchObject({ ok: false, error: { status: 403 } });
  });
});
