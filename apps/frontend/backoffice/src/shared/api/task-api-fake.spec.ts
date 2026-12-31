import type { ApiResult } from './api-result';
import type { TaskCommand } from './task-api';
import { type FakeTaskApi, fakeTask, fakeTaskApi } from './task-api-fake';
import { PURCHASE_DATA } from './task-brief-test-kit';
import { ANY_MEMBER } from './task-candidates-contract';
import type { TaskData } from './task-contract';

const WS = 'w-1';
const PAST = '2000-01-01T00:00:00.000Z';
const CALLER = { personId: 'p-1', roles: ['r-1'], assigns: false };

function command(taskId: string): TaskCommand {
  return { workspaceId: WS, taskId, idempotencyKey: 'k' };
}

interface ReadCommand {
  readonly api: FakeTaskApi;
  readonly taskId: string;
}

/** O comando sobre a revisão que a pessoa acabou de ler; a tarefa que ela não vê vai como `0`. */
async function revised({ api, taskId }: ReadCommand) {
  const seen = await api.viewTask(command(taskId));
  return { ...command(taskId), revision: seen.ok ? seen.value.revision : 0 };
}

function seeds(): TaskData[] {
  return [
    fakeTask({
      taskId: 'mine.1',
      candidates: [
        { kind: 'group', id: 'g-9' },
        { kind: 'person', id: 'p-1' },
      ],
    }),
    fakeTask({ taskId: 'role.1', candidates: [{ kind: 'role', id: 'r-1' }] }),
    fakeTask({
      taskId: 'other.1',
      candidates: [{ kind: 'person', id: 'p-2' }],
    }),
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

  it('entrega a tarefa de um grupo, cargo ou unidade a quem está nele', async () => {
    const position = { kind: 'position', id: 'c-1' } as const;
    const tasks = [
      fakeTask({ taskId: 'position.1', candidates: [position] }),
      fakeTask({
        taskId: 'unit.1',
        candidates: [{ kind: 'unit', id: 'c-1' }],
      }),
    ];
    const api = fakeTaskApi(tasks, {
      caller: { ...CALLER, groups: [position] },
    });

    const mine = await api.listMyTasks({ workspaceId: WS });

    expect(mine.ok && mine.value.items.map((task) => task.taskId)).toEqual([
      'position.1',
    ]);
  });

  it('diz a quem distribui as tarefas por quais ele responde, na semente e na que entra depois', async () => {
    const api = fakeTaskApi(seeds(), { caller: { ...CALLER, assigns: true } });
    api.add(
      fakeTask({ taskId: 'new.1', candidates: [{ kind: 'role', id: 'r-9' }] }),
    );

    const all = await api.listTasks({ workspaceId: WS });

    const eligible =
      all.ok && all.value.items.map((task) => [task.taskId, task.eligible]);
    expect(eligible).toEqual([
      ['mine.1', true],
      ['role.1', true],
      ['other.1', false],
      ['held.1', true],
      ['late.1', true],
      ['gone.1', true],
      ['new.1', false],
    ]);
  });
});

describe('fakeTaskApi: assumir, devolver e decidir', () => {
  it('assume, repete sem efeito, devolve e recusa a de outra pessoa', async () => {
    const api = fakeTaskApi(seeds(), { caller: CALLER });

    const claimed = await api.claimTask(command('mine.1'));
    const again = await api.claimTask(command('mine.1'));
    const released = await api.releaseTask(
      await revised({ api, taskId: 'mine.1' }),
    );
    const releasedAgain = await api.releaseTask(
      await revised({ api, taskId: 'mine.1' }),
    );

    expect(claimed.ok && claimed.value.claim?.personId).toBe('p-1');
    expect(again.ok).toBe(true);
    expect(released.ok && released.value.claim).toBeNull();
    expect(releasedAgain.ok).toBe(true);
    expect(codeOf(await api.claimTask(command('held.1')))).toBe(
      'task_already_claimed',
    );
    expect(
      codeOf(await api.releaseTask(await revised({ api, taskId: 'held.1' }))),
    ).toBe('not_assignee');
  });

  it('recusa assumir a vencida, a superada e a que não está no mapa', async () => {
    const api = fakeTaskApi(seeds(), { caller: CALLER });

    expect(codeOf(await api.claimTask(command('late.1')))).toBe('task_expired');
    expect(codeOf(await api.claimTask(command('gone.1')))).toBe(
      'task_superseded',
    );
    expect(codeOf(await api.claimTask(command('nada.1')))).toBe('not_found');
    expect(
      codeOf(await api.releaseTask(await revised({ api, taskId: 'nada.1' }))),
    ).toBe('not_found');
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

    expect(
      codeOf(
        await api.releaseTask(await revised({ api, taskId: 'run-1.a-1' })),
      ),
    ).toBe('task_closed');
  });
});

describe('fakeTaskApi: atributos de instância', () => {
  it('nasce ativa, na prioridade padrão e sem dono, e segue a posse e a decisão', async () => {
    const api = fakeTaskApi(seeds(), { caller: CALLER });

    const [free] = api.tasks();
    const claimed = await api.claimTask(command('mine.1'));
    const released = await api.releaseTask(
      await revised({ api, taskId: 'mine.1' }),
    );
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
      ...(await revised({ api, taskId: 'held.1' })),
      priority: 0,
    });
    const ended = await api.prioritizeTask({
      ...(await revised({ api, taskId: 'gone.1' })),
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
      ...(await revised({ api, taskId: 'mine.1' })),
      priority: 0,
    });

    expect(codeOf(refused)).toBe('forbidden');
    expect(api.prioritizations).toHaveLength(1);
  });
});

describe('fakeTaskApi: reatribuir', () => {
  it('troca os candidatos com tasks:assign, solta quem tinha assumido e recusa quem não participa', async () => {
    const api = fakeTaskApi(seeds(), {
      caller: { ...CALLER, assigns: true },
      members: ['p-1', 'p-2'],
    });

    const assigned = await api.assignTask({
      ...(await revised({ api, taskId: 'held.1' })),
      candidates: [
        { kind: 'role', id: 'r-1' },
        { kind: 'person', id: 'p-2' },
      ],
    });
    const outsider = await api.assignTask({
      ...(await revised({ api, taskId: 'mine.1' })),
      candidates: [
        { kind: 'person', id: 'p-2' },
        { kind: 'person', id: 'p-9' },
      ],
    });
    const ended = await api.assignTask({
      ...(await revised({ api, taskId: 'gone.1' })),
      candidates: [ANY_MEMBER],
    });
    const missing = await api.assignTask({
      ...(await revised({ api, taskId: 'nada.1' })),
      candidates: [ANY_MEMBER],
    });

    expect(assigned.ok && assigned.value).toMatchObject({
      candidates: [
        { kind: 'role', id: 'r-1' },
        { kind: 'person', id: 'p-2' },
      ],
      claim: null,
    });
    expect(codeOf(outsider)).toBe('assignee_not_member');
    expect(!outsider.ok && outsider.error.problem?.fields).toEqual([
      { name: 'p-9', message: 'Não participa deste espaço.' },
    ]);
    expect(codeOf(ended)).toBe('task_superseded');
    expect(codeOf(missing)).toBe('not_found');
  });

  it('diz se quem reatribuiu ainda responde pela tarefa', async () => {
    const api = fakeTaskApi(seeds(), { caller: { ...CALLER, assigns: true } });

    const given = await api.assignTask({
      ...(await revised({ api, taskId: 'mine.1' })),
      candidates: [{ kind: 'person', id: 'p-9' }],
    });
    const kept = await api.assignTask({
      ...(await revised({ api, taskId: 'mine.1' })),
      candidates: [ANY_MEMBER],
    });

    expect(given.ok && given.value.eligible).toBe(false);
    expect(kept.ok && kept.value.eligible).toBe(true);
  });

  it('recusa reatribuir sem tasks:assign', async () => {
    const api = fakeTaskApi(seeds(), { caller: CALLER });

    const refused = await api.assignTask({
      ...(await revised({ api, taskId: 'mine.1' })),
      candidates: [ANY_MEMBER],
    });

    expect(codeOf(refused)).toBe('forbidden');
    expect(api.assignments).toHaveLength(1);
  });
});

describe('fakeTaskApi: dados do processo', () => {
  it('traz os dados só no detalhe, e não nas listas nem nas respostas dos comandos', async () => {
    const api = fakeTaskApi([fakeTask({ processData: PURCHASE_DATA })]);
    const on = command('run-1.a-1');

    const listed = await api.listTasks({ workspaceId: WS });
    const mine = await api.listMyTasks({ workspaceId: WS });
    const claimed = await api.claimTask(on);
    const released = await api.releaseTask(
      await revised({ api, taskId: on.taskId }),
    );
    const detail = await api.viewTask(on);

    expect(listed.ok && listed.value.items[0]?.processData).toBeUndefined();
    expect(mine.ok && mine.value.items[0]?.processData).toBeUndefined();
    expect(claimed.ok && claimed.value.processData).toBeUndefined();
    expect(released.ok && released.value.processData).toBeUndefined();
    expect(detail.ok && detail.value.processData).toEqual(PURCHASE_DATA);
  });

  it('dá à tarefa sem assunto o nome da etapa', () => {
    expect(fakeTask({ stepName: 'Aprovar compra' }).subject).toBe(
      'Aprovar compra',
    );
    expect(fakeTask({ subject: 'Compra de Notebook' })).toMatchObject({
      subject: 'Compra de Notebook',
      stepName: 'Revisar contrato',
    });
  });
});

describe('fakeTaskApi: revisão lida', () => {
  it('recusa o comando sobre uma revisão que já mudou', async () => {
    const api = fakeTaskApi(seeds(), { caller: { ...CALLER, assigns: true } });
    const read = await revised({ api, taskId: 'mine.1' });
    await api.prioritizeTask({ ...read, priority: 1 });

    const refused = await api.prioritizeTask({ ...read, priority: 2 });

    expect(codeOf(refused)).toBe('precondition_failed');
  });
});
