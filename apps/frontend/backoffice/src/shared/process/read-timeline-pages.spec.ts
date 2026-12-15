import { failed, succeeded } from '@/shared/api/api-result';
import type { TimelineEntry } from '@/shared/api/run-contract';

import { readTimelinePages } from './read-timeline-pages';

function entry(eventId: string): TimelineEntry {
  return { eventId } as TimelineEntry;
}

function pagedApi(pages: readonly (readonly string[])[]) {
  const listTimeline = vi.fn(
    async ({ cursor }: { readonly cursor?: string }) => {
      const index = cursor === undefined ? 0 : Number(cursor);
      const items = (pages[index] ?? []).map(entry);
      const next = index + 1 < pages.length ? String(index + 1) : null;
      return succeeded({ items, nextCursor: next });
    },
  );
  return { api: { listTimeline }, listTimeline };
}

describe('readTimelinePages', () => {
  it('lê só a primeira página quando pede uma', async () => {
    const { api, listTimeline } = pagedApi([['a'], ['b']]);

    const result = await readTimelinePages({
      api: api as never,
      workspaceId: 'w',
      runId: 'r',
      pages: 1,
    });

    expect(listTimeline).toHaveBeenCalledTimes(1);
    expect(result).toEqual({
      ok: true,
      value: { items: [entry('a')], nextCursor: '1', pages: 1 },
    });
  });

  it('lê a mesma quantidade de páginas que a tela já mostrava', async () => {
    const { api, listTimeline } = pagedApi([['a'], ['b'], ['c']]);

    const result = await readTimelinePages({
      api: api as never,
      workspaceId: 'w',
      runId: 'r',
      pages: 2,
    });

    expect(listTimeline).toHaveBeenCalledTimes(2);
    expect(result.ok && result.value.items).toEqual([entry('a'), entry('b')]);
    expect(result.ok && result.value.nextCursor).toBe('2');
  });

  it('para quando a linha do tempo acaba antes das páginas pedidas', async () => {
    const { api } = pagedApi([['a']]);

    const result = await readTimelinePages({
      api: api as never,
      workspaceId: 'w',
      runId: 'r',
      pages: 5,
    });

    expect(result.ok && result.value).toMatchObject({
      nextCursor: null,
      pages: 1,
    });
  });

  it('devolve a falha de uma página', async () => {
    const api = {
      listTimeline: vi.fn(async () => failed({ kind: 'server' })),
    };

    const result = await readTimelinePages({
      api: api as never,
      workspaceId: 'w',
      runId: 'r',
      pages: 2,
    });

    expect(result.ok).toBe(false);
  });
});
