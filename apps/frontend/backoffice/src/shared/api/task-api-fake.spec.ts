import type { ApiResult } from './api-result';
import type { TaskCommand } from './task-api';
import { fakeTask, fakeTaskApi } from './task-api-fake';
import type { TaskData } from './task-contract';

const WS = 'w-1';
const PAST = '2000-01-01T00:00:00.000Z';
const CALLER = { personId: 'p-1', roles: ['r-1'], assigns: false };

function command(taskId: string): TaskCommand {
  return { workspaceId: WS, taskId, idempotencyKey: 'k' };
}

function seeds(): TaskData[] {
  return [
    fakeTask({ taskId: 'mine.1', assignee: { kind: 'person', id: 'p-1' } }),
    fakeTask({ taskId: 'role.1', assignee: { kind: 'role', id: 'r-1' } }),
    fakeTask({ taskId: 'other.1', assignee: { kind: 'person', id: 'p-2' } }),
    fakeTask({
      taskId: 'held.1',
      claim: { personId: 'p-2', claimedAt: PAST },
    }),
    fakeTask({ taskId: 'late.1', dueAt: PAST }),
    fakeTask({ taskId: 'gone.1', state: 'superseded' }),
  ];
}

function codeOf(result: ApiResult<unknown>): string | undefined {
  return result.ok ? undefined : result.error.problem?.type;
}

describe('fakeTaskApi: quem vê e quem responde', () => {
  it('mostra na caixa só o que a pessoa responde, e esconde da lista o que ela não vê', async () => {
    const api = fakeTaskApi(seeds(), { caller: CALLER });

    const mine = await api.listMyTasks({ workspaceId: WS, state: 'open' });
    const all = await api.listTasks({ workspaceId: WS });
    const hidden = await api.viewTask({ workspaceId: WS, taskId: 'other.1' });

    expect(mine.ok && mine.value.items.map((task) => task.taskId)).toEqual([
      'mine.1',
      'role.1',
      'held.1',
      'late.1',
    ]);
    expect(all.ok && all.value.items).toHaveLength(5);
    expect(codeOf(hidden)).toBe('not_found');
  });
});

describe('fakeTaskApi: assumir, devolver e decidir', () => {
  it('assume, repete sem efeito, devolve e recusa a de outra pessoa', async () => {
    const api = fakeTaskApi(seeds(), { caller: CALLER });

    const claimed = await api.claimTask(command('mine.1'));
    const again = await api.claimTask(command('mine.1'));
    const released = await api.releaseTask(command('mine.1'));
    const releasedAgain = await api.releaseTask(command('mine.1'));

    expect(claimed.ok && claimed.value.claim?.personId).toBe('p-1');
    expect(again.ok).toBe(true);
    expect(released.ok && released.value.claim).toBeNull();
    expect(releasedAgain.ok).toBe(true);
    expect(codeOf(await api.claimTask(command('held.1')))).toBe(
      'task_already_claimed',
    );
    expect(codeOf(await api.releaseTask(command('held.1')))).toBe(
      'not_assignee',
    );
  });

  it('recusa assumir a vencida, a superada e a que não está no mapa', async () => {
    const api = fakeTaskApi(seeds(), { caller: CALLER });

    expect(codeOf(await api.claimTask(command('late.1')))).toBe('task_expired');
    expect(codeOf(await api.claimTask(command('gone.1')))).toBe(
      'task_superseded',
    );
    expect(codeOf(await api.claimTask(command('nada.1')))).toBe('not_found');
    expect(codeOf(await api.releaseTask(command('nada.1')))).toBe('not_found');
  });

  it('recusa assumir a quem não responde e decidir a tarefa com outra pessoa', async () => {
    const api = fakeTaskApi(seeds(), {
      caller: { ...CALLER, assigns: true },
    });

    expect(codeOf(await api.claimTask(command('other.1')))).toBe(
      'not_eligible',
    );
    const decided = await api.decideTask({
      ...command('held.1'),
      action: 'complete',
    });
    expect(codeOf(decided)).toBe('not_assignee');
  });

  it('devolve com o erro do estado a tarefa que terminou depois de assumida', async () => {
    const api = fakeTaskApi(
      [
        fakeTask({
          state: 'closed',
          claim: { personId: 'p-1', claimedAt: PAST },
        }),
      ],
      { caller: CALLER },
    );

    expect(codeOf(await api.releaseTask(command('run-1.a-1')))).toBe(
      'task_closed',
    );
  });
});

describe('fakeTaskApi: atributos de instância', () => {
  it('nasce ativa, na prioridade padrão e sem dono, e segue a posse e a decisão', async () => {
    const api = fakeTaskApi(seeds(), { caller: CALLER });

    const [free] = api.tasks();
    const claimed = await api.claimTask(command('mine.1'));
    const released = await api.releaseTask(command('mine.1'));
    await api.decideTask({ ...command('mine.1'), action: 'complete' });
    const decided = await api.viewTask(command('mine.1'));

    expect(free).toMatchObject({
      priority: 5,
      activityState: 'active',
      actualOwner: null,
    });
    expect(claimed.ok && claimed.value.actualOwner).toBe('p-1');
    expect(released.ok && released.value.actualOwner).toBeNull();
    expect(decided.ok && decided.value).toMatchObject({
      activityState: 'completed',
      actualOwner: 'p-1',
    });
  });

  it('lê do estado e da posse da semente o ciclo de vida e o dono', () => {
    const api = fakeTaskApi(seeds());

    const attributes = api
      .tasks()
      .filter((task) => ['held.1', 'gone.1'].includes(task.taskId))
      .map((task) => [task.activityState, task.actualOwner]);

    expect(attributes).toEqual([
      ['active', 'p-2'],
      ['terminated', null],
    ]);
  });

  it('muda a prioridade com tasks:assign, sem soltar a tarefa, e recusa a que terminou', async () => {
    const api = fakeTaskApi(seeds(), { caller: { ...CALLER, assigns: true } });

    const changed = await api.prioritizeTask({
      ...command('held.1'),
      priority: 0,
    });
    const ended = await api.prioritizeTask({
      ...command('gone.1'),
      priority: 0,
    });

    expect(changed.ok && changed.value).toMatchObject({
      priority: 0,
      actualOwner: 'p-2',
    });
    expect(codeOf(ended)).toBe('task_superseded');
  });

  it('recusa mudar a prioridade sem tasks:assign', async () => {
    const api = fakeTaskApi(seeds(), { caller: CALLER });

    const refused = await api.prioritizeTask({
      ...command('mine.1'),
      priority: 0,
    });

    expect(codeOf(refused)).toBe('forbidden');
    expect(api.prioritizations).toHaveLength(1);
  });
});

describe('fakeTaskApi: reatribuir', () => {
  it('reatribui com tasks:assign, solta quem tinha assumido e recusa quem não participa', async () => {
    const api = fakeTaskApi(seeds(), {
      caller: { ...CALLER, assigns: true },
      members: ['p-1', 'p-2'],
    });

    const assigned = await api.assignTask({
      ...command('held.1'),
      assignee: { kind: 'role', id: 'r-1' },
    });
    const outsider = await api.assignTask({
      ...command('mine.1'),
      assignee: { kind: 'person', id: 'p-9' },
    });
    const ended = await api.assignTask({
      ...command('gone.1'),
      assignee: { kind: 'anyone', id: null },
    });
    const missing = await api.assignTask({
      ...command('nada.1'),
      assignee: { kind: 'anyone', id: null },
    });

    expect(assigned.ok && assigned.value).toMatchObject({
      assignee: { kind: 'role', id: 'r-1' },
      claim: null,
    });
    expect(codeOf(outsider)).toBe('assignee_not_member');
    expect(codeOf(ended)).toBe('task_superseded');
    expect(codeOf(missing)).toBe('not_found');
  });

  it('recusa reatribuir sem tasks:assign', async () => {
    const api = fakeTaskApi(seeds(), { caller: CALLER });

    const refused = await api.assignTask({
      ...command('mine.1'),
      assignee: { kind: 'anyone', id: null },
    });

    expect(codeOf(refused)).toBe('forbidden');
    expect(api.assignments).toHaveLength(1);
  });
});
