import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';

import { failed } from '@/shared/api/api-result';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  fakeRun,
  fakeRunApi,
  fakeTimelineEntry,
} from '@/shared/api/run-api-fake';

import { useCardRun } from './use-card-run';

function setup() {
  const runs = fakeRunApi([fakeRun()]);
  runs.setTimeline('run-1', [
    fakeTimelineEntry({ eventId: 'e-3' }),
    fakeTimelineEntry({ eventId: 'e-2' }),
    fakeTimelineEntry({ eventId: 'e-1' }),
  ]);
  runs.setPageSize(1);
  const wrapper = ({ children }: { readonly children: ReactNode }) => (
    <PanelApiProvider value={{ runs } as unknown as PanelApi}>
      {children}
    </PanelApiProvider>
  );
  const hook = renderHook(
    () =>
      useCardRun({
        workspaceId: 'w-1',
        cardId: 'c-1',
        reserved: { runId: 'run-1', startPending: false },
      }),
    { wrapper },
  );
  return { runs, hook };
}

const ids = (timeline: readonly { readonly eventId: string }[]) =>
  timeline.map((entry) => entry.eventId);

describe('useCardRun: linha do tempo', () => {
  it('lê a primeira página e traz a seguinte quando a pessoa pede', async () => {
    const { hook } = setup();
    await waitFor(() => expect(hook.result.current.phase.kind).toBe('ready'));
    expect(ids(hook.result.current.timeline)).toEqual(['e-3']);
    expect(hook.result.current.hasMoreTimeline).toBe(true);

    act(() => hook.result.current.loadMoreTimeline());

    await waitFor(() =>
      expect(ids(hook.result.current.timeline)).toEqual(['e-3', 'e-2']),
    );
    expect(hook.result.current.loadingMoreTimeline).toBe(false);
  });

  it('mostra o erro quando a página seguinte falha, mantém o lido e tenta de novo', async () => {
    const { runs, hook } = setup();
    await waitFor(() => expect(hook.result.current.phase.kind).toBe('ready'));
    runs.failNext('listTimeline', failed({ kind: 'server' }));

    act(() => hook.result.current.loadMoreTimeline());

    await waitFor(() =>
      expect(hook.result.current.timelineError).not.toBeNull(),
    );
    expect(ids(hook.result.current.timeline)).toEqual(['e-3']);
    expect(hook.result.current.hasMoreTimeline).toBe(true);

    act(() => hook.result.current.loadMoreTimeline());

    await waitFor(() =>
      expect(ids(hook.result.current.timeline)).toEqual(['e-3', 'e-2']),
    );
    expect(hook.result.current.timelineError).toBeNull();
  });

  it('relê as mesmas páginas que já estavam na tela', async () => {
    const { hook } = setup();
    await waitFor(() => expect(hook.result.current.phase.kind).toBe('ready'));
    act(() => hook.result.current.loadMoreTimeline());
    await waitFor(() => expect(hook.result.current.timeline).toHaveLength(2));

    act(() => hook.result.current.reload());

    await waitFor(() => expect(hook.result.current.hasMoreTimeline).toBe(true));
    expect(ids(hook.result.current.timeline)).toEqual(['e-3', 'e-2']);
  });
});
