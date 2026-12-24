import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';

import { type ApiResult, failed, succeeded } from '@/shared/api/api-result';
import type { Page } from '@/shared/api/board-contract';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import type { TaskApi } from '@/shared/api/task-api';
import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';
import type { TaskData } from '@/shared/api/task-contract';

import { useMyTasks } from './use-my-tasks';

type InboxPage = ApiResult<Page<TaskData>>;

interface PageParams {
  readonly taskIds: readonly string[];
  readonly nextCursor: string | null;
}

function pageOf({ taskIds, nextCursor }: PageParams): InboxPage {
  const items = taskIds.map((taskId) => fakeTask({ taskId }));
  return succeeded({ items, nextCursor });
}

interface WrapperProps {
  readonly children: ReactNode;
}

/** A caixa lida de um `task` que devolve as páginas dadas, uma por pedido. */
function renderMyTasks(pages: readonly InboxPage[]) {
  const pending = [...pages];
  const listMyTasks = vi.fn<TaskApi['listMyTasks']>(async () => {
    const page = pending.shift();
    if (page === undefined) {
      throw new Error('A caixa pediu uma página a mais.');
    }
    return page;
  });
  const api = { tasks: { ...fakeTaskApi(), listMyTasks } };
  const wrapper = ({ children }: WrapperProps) => (
    <PanelApiProvider value={api as unknown as PanelApi}>
      {children}
    </PanelApiProvider>
  );
  const { result } = renderHook(() => useMyTasks('w-1'), { wrapper });
  return { result, listMyTasks };
}

describe('useMyTasks', () => {
  it('passa pela página vazia do meio da caixa até a que tem tarefa', async () => {
    const { result, listMyTasks } = renderMyTasks([
      pageOf({ taskIds: [], nextCursor: 'c-1' }),
      pageOf({ taskIds: [], nextCursor: 'c-2' }),
      pageOf({ taskIds: ['run-1.a-1'], nextCursor: null }),
    ]);

    await waitFor(() => expect(result.current.phase.kind).toBe('ready'));

    expect(result.current.tasks.map((task) => task.taskId)).toEqual([
      'run-1.a-1',
    ]);
    expect(result.current.hasMore).toBe(false);
    expect(listMyTasks.mock.calls.map(([listing]) => listing.cursor)).toEqual([
      undefined,
      'c-1',
      'c-2',
    ]);
  });

  it('fica vazia quando a última página não tem tarefa', async () => {
    const { result } = renderMyTasks([
      pageOf({ taskIds: [], nextCursor: 'c-1' }),
      pageOf({ taskIds: [], nextCursor: null }),
    ]);

    await waitFor(() => expect(result.current.phase.kind).toBe('ready'));

    expect(result.current.tasks).toEqual([]);
    expect(result.current.hasMore).toBe(false);
  });

  it('mostra a falha da página que vinha depois da vazia', async () => {
    const { result } = renderMyTasks([
      pageOf({ taskIds: [], nextCursor: 'c-1' }),
      failed({ kind: 'server', status: 500 }),
    ]);

    await waitFor(() =>
      expect(result.current.phase).toEqual({
        kind: 'failed',
        message:
          'O servidor encontrou um problema. Tente de novo em instantes.',
      }),
    );
  });

  it('mostra uma vez só a tarefa que volta na página seguinte', async () => {
    const { result } = renderMyTasks([
      pageOf({ taskIds: ['run-1.a-1', 'run-2.a-1'], nextCursor: 'c-1' }),
      pageOf({ taskIds: ['run-1.a-1', 'run-3.a-1'], nextCursor: null }),
    ]);
    await waitFor(() => expect(result.current.hasMore).toBe(true));

    act(() => result.current.loadMore());
    await waitFor(() => expect(result.current.hasMore).toBe(false));

    expect(result.current.tasks.map((task) => task.taskId)).toEqual([
      'run-1.a-1',
      'run-2.a-1',
      'run-3.a-1',
    ]);
  });
});
