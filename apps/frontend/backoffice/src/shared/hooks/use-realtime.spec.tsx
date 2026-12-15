import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';
import type { Mock } from 'vitest';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import type { RealtimeStatus } from '@/shared/api/realtime-channel';
import { RealtimeProvider } from '@/shared/api/realtime-context';
import {
  changeOf,
  createFakeChannel,
  type FakeChannel,
} from '@/shared/api/realtime-test-kit';

import { type UseRealtimeParams, useRealtime } from './use-realtime';

interface RenderedHook {
  readonly result: { readonly current: RealtimeStatus };
  readonly rerender: (overrides: Partial<UseRealtimeParams>) => void;
  readonly unmount: () => void;
}

interface Rendered {
  readonly channel: FakeChannel;
  readonly onChange: Mock;
  readonly onResync: Mock;
  readonly reloadSession: Mock;
  readonly hook: RenderedHook;
}

function setup(initial: Partial<UseRealtimeParams> = {}): Rendered {
  const channel = createFakeChannel();
  const onChange = vi.fn();
  const onResync = vi.fn();
  const reloadSession = vi.fn();
  const session: Session = {
    status: 'ready',
    user: null,
    permissions: new Set(),
    reload: reloadSession,
  };
  const wrapper = ({ children }: { readonly children: ReactNode }) => (
    <SessionProvider value={session}>
      <RealtimeProvider value={channel}>{children}</RealtimeProvider>
    </SessionProvider>
  );
  const hook = renderHook(
    (overrides: Partial<UseRealtimeParams>) =>
      useRealtime({
        workspaceId: 'ws-1',
        resources: ['board:b1'],
        onChange,
        onResync,
        ...initial,
        ...overrides,
      }),
    { wrapper, initialProps: {} },
  );
  return { channel, onChange, onResync, reloadSession, hook };
}

describe('useRealtime', () => {
  beforeEach(() => {
    sessionStorage.clear();
  });

  it('abre uma conexão com os recursos da tela no workspace ativo', () => {
    const { channel } = setup({ resources: ['board:b1', 'card:c1'] });

    expect(channel.opened).toHaveLength(1);
    expect(channel.opened[0]).toMatchObject({
      workspaceId: 'ws-1',
      resources: ['board:b1', 'card:c1'],
    });
  });

  it('relê quando chega uma revisão maior que a lida', () => {
    const { channel, onChange } = setup();

    act(() => channel.listener().change(changeOf('board', 'b1', 3)));

    expect(onChange).toHaveBeenCalledTimes(1);
    expect(onChange).toHaveBeenCalledWith(changeOf('board', 'b1', 3));
  });

  it('não relê quando a revisão se repete ou é menor', () => {
    const { channel, onChange } = setup();

    act(() => channel.listener().change(changeOf('board', 'b1', 3)));
    act(() => channel.listener().change(changeOf('board', 'b1', 3)));
    act(() => channel.listener().change(changeOf('board', 'b1', 2)));
    act(() => channel.listener().change(changeOf('board', 'b1', 4)));

    expect(onChange).toHaveBeenCalledTimes(2);
  });

  it('não relê a revisão que a própria tela já leu', () => {
    const { channel, onChange } = setup({
      knownRevision: (key) => (key === 'board:b1' ? 5 : undefined),
    });

    act(() => channel.listener().change(changeOf('board', 'b1', 5)));
    act(() => channel.listener().change(changeOf('card', 'c1', 1)));

    expect(onChange).toHaveBeenCalledTimes(1);
    expect(onChange).toHaveBeenCalledWith(changeOf('card', 'c1', 1));
  });

  it('relê tudo no reset e volta a aceitar a mesma revisão', () => {
    const { channel, onChange, onResync } = setup();
    act(() => channel.listener().change(changeOf('board', 'b1', 3)));

    act(() => channel.listener().reset());
    act(() => channel.listener().change(changeOf('board', 'b1', 3)));

    expect(onResync).toHaveBeenCalledTimes(1);
    expect(onChange).toHaveBeenCalledTimes(2);
  });

  it('relê tudo quando a conexão volta de uma queda, e só então', () => {
    const { channel, onResync } = setup();

    act(() => channel.listener().ready({ afterDrop: false }));
    expect(onResync).not.toHaveBeenCalled();

    act(() => channel.listener().ready({ afterDrop: true }));
    expect(onResync).toHaveBeenCalledTimes(1);
  });

  it('mostra o estado da conexão enquanto reconecta e some quando volta', () => {
    const { channel, hook } = setup();
    expect(hook.result.current).toBe('connecting');

    act(() => channel.listener().status('reconnecting'));
    expect(hook.result.current).toBe('reconnecting');

    act(() => channel.listener().status('open'));
    expect(hook.result.current).toBe('open');
  });

  it('fecha a conexão ao trocar de workspace e abre outra', () => {
    const { channel, hook } = setup();

    hook.rerender({ workspaceId: 'ws-2' });

    expect(channel.closed).toEqual([0]);
    expect(channel.opened.map((open) => open.workspaceId)).toEqual([
      'ws-1',
      'ws-2',
    ]);
  });

  it('fecha a conexão ao desmontar', () => {
    const { channel, hook } = setup();

    hook.unmount();

    expect(channel.closed).toEqual([0]);
  });

  it('não abre conexão sem workspace, sem recursos ou desligada', () => {
    expect(setup({ workspaceId: undefined }).channel.opened).toHaveLength(0);
    expect(setup({ resources: [] }).channel.opened).toHaveLength(0);
    expect(setup({ enabled: false }).channel.opened).toHaveLength(0);
  });

  it('relê a sessão quando a conexão fecha de vez, uma vez por minuto', () => {
    const { channel, reloadSession } = setup();

    act(() => channel.listener().status('closed'));
    act(() => channel.listener().status('closed'));

    expect(reloadSession).toHaveBeenCalledTimes(1);
  });
});
