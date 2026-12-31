import { act, renderHook } from '@testing-library/react';
import type { ReactNode } from 'react';

import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';
import {
  ANY_MEMBER,
  type TaskCandidate,
} from '@/shared/api/task-candidates-contract';

import { useReassignment } from './use-reassignment';

const TASK = fakeTask();
const BRUNO: TaskCandidate = { kind: 'person', id: 'p-2' };
const CARLA: TaskCandidate = { kind: 'person', id: 'p-3' };
const FISCAL: TaskCandidate = { kind: 'group', id: 'g-1' };

interface WrapperProps {
  readonly children: ReactNode;
}

function renderReassignment(tasks: FakeTaskApi) {
  const onDone = vi.fn();
  const wrapper = ({ children }: WrapperProps) => (
    <PanelApiProvider value={{ tasks } as unknown as PanelApi}>
      {children}
    </PanelApiProvider>
  );
  const { result } = renderHook(
    () => useReassignment({ workspaceId: 'w-1', onDone }),
    { wrapper },
  );
  return { result, onDone };
}

describe('useReassignment', () => {
  it('na revisão antiga relê a tarefa, e a segunda tentativa leva a atual', async () => {
    const tasks = fakeTaskApi([TASK]);
    const { result } = renderReassignment(tasks);
    act(() => result.current.open(TASK));
    await tasks.prioritizeTask({
      workspaceId: 'w-1',
      taskId: TASK.taskId,
      idempotencyKey: 'outra-pessoa',
      priority: 1,
      revision: 1,
    });

    await act(() => result.current.confirm([BRUNO]));

    expect(result.current.problem).toContain('alterada por outra pessoa');
    expect(result.current.task?.revision).toBe(2);

    await act(() => result.current.confirm([BRUNO]));

    expect(tasks.assignments.at(-1)?.revision).toBe(2);
    expect(result.current.task).toBeNull();
  });

  it('manda os candidatos da tarefa na janela, fecha e avisa', async () => {
    const tasks = fakeTaskApi([TASK]);
    const { result, onDone } = renderReassignment(tasks);

    act(() => result.current.open(TASK));
    await act(() => result.current.confirm([FISCAL, BRUNO]));

    expect(tasks.assignments).toEqual([
      {
        workspaceId: 'w-1',
        taskId: TASK.taskId,
        idempotencyKey: expect.any(String),
        candidates: [FISCAL, BRUNO],
        revision: 1,
      },
    ]);
    expect(result.current.task).toBeNull();
    expect(result.current.busy).toBe(false);
    expect(onDone).toHaveBeenCalledWith(
      'Revisar contrato: tarefa reatribuída.',
    );
  });

  it('guarda na janela o motivo e as pessoas recusadas, e os limpa ao abrir de novo', async () => {
    const tasks = fakeTaskApi([TASK], { members: ['p-1', 'p-2'] });
    const { result, onDone } = renderReassignment(tasks);

    act(() => result.current.open(TASK));
    await act(() => result.current.confirm([BRUNO, CARLA]));

    expect(result.current.task).toBe(TASK);
    expect(result.current.problem).toContain(
      'Uma das pessoas escolhidas não participa mais deste espaço.',
    );
    expect(result.current.refused).toEqual(['p-3']);
    expect(onDone).not.toHaveBeenCalled();

    act(() => result.current.open(TASK));
    expect(result.current.problem).toBe('');
    expect(result.current.refused).toEqual([]);
  });

  it('não aponta ninguém na recusa que não é de uma pessoa', async () => {
    const closed = fakeTask({ state: 'closed' });
    const { result } = renderReassignment(fakeTaskApi([closed]));

    act(() => result.current.open(closed));
    await act(() => result.current.confirm([ANY_MEMBER]));

    expect(result.current.problem).toBe(
      'Revisar contrato: Esta tarefa já foi decidida ou fechada. Atualize a lista para ver as abertas.',
    );
    expect(result.current.refused).toEqual([]);
  });

  it('com a janela fechada, não manda nada', async () => {
    const tasks = fakeTaskApi([TASK]);
    const { result } = renderReassignment(tasks);

    act(() => result.current.open(TASK));
    act(() => result.current.close());
    await act(() => result.current.confirm([ANY_MEMBER]));

    expect(tasks.assignments).toEqual([]);
  });
});
