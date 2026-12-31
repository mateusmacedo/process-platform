import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';
import { taskRefusal } from '@/shared/api/task-api-fake-rules';

import {
  ME,
  renderInbox,
  row,
  seededTasks,
  WORKSPACE_ID,
} from './task-inbox-test-kit';

const STEP = 'Revisar contrato';
const ACTION = `Alterar prioridade: ${STEP}`;
const CLAIMED_AT = '2026-12-10T11:00:00.000Z';
const DISTRIBUTOR = ['tasks:read', 'tasks:complete', 'tasks:assign'];
const ALL = '';

function tasksOfEachPriority(): FakeTaskApi {
  return fakeTaskApi([
    fakeTask({ taskId: 'run-1.a-1', stepName: STEP, priority: 0 }),
    fakeTask({ taskId: 'run-2.a-1', stepName: 'Atender chamado' }),
  ]);
}

async function openPriority(): Promise<HTMLElement> {
  fireEvent.click(await screen.findByRole('button', { name: ACTION }));
  return screen.findByRole('dialog', { name: ACTION });
}

function confirmButton(dialog: HTMLElement): HTMLButtonElement {
  const button = within(dialog).getByRole('button', {
    name: 'Alterar prioridade',
  });
  return button as HTMLButtonElement;
}

function choosePriority(dialog: HTMLElement, priority: string) {
  fireEvent.change(within(dialog).getByLabelText('Prioridade'), {
    target: { value: priority },
  });
}

async function filterBy(priority: string) {
  fireEvent.change(await screen.findByLabelText('Filtrar por prioridade'), {
    target: { value: priority },
  });
}

describe('TaskInbox: prioridade, estado e dono efetivo', () => {
  it('mostra a prioridade, o estado e o dono efetivo de cada tarefa', async () => {
    renderInbox({
      tasks: fakeTaskApi([
        fakeTask({
          taskId: 'run-1.a-1',
          stepName: STEP,
          priority: 0,
          claim: { personId: ME, claimedAt: CLAIMED_AT },
        }),
        fakeTask({ taskId: 'run-2.a-1', stepName: 'Atender chamado' }),
      ]),
    });

    await screen.findByText('2 tarefas abertas');

    for (const name of ['Prioridade', 'Estado', 'Dono efetivo']) {
      expect(screen.getByRole('columnheader', { name })).toBeTruthy();
    }
    const mine = within(row(/Revisar contrato/));
    expect(mine.getByText('0 (a mais alta)')).toBeTruthy();
    expect(mine.getByText('Ativa')).toBeTruthy();
    expect(mine.getByText('Você')).toBeTruthy();
    const free = within(row(/Atender chamado/));
    expect(free.getByText('5 (padrão)')).toBeTruthy();
    expect(free.getByText('Ninguém')).toBeTruthy();
  });
});

describe('TaskInbox: alterar a prioridade', () => {
  it('na revisão antiga mostra a prioridade de agora, conserva a escolha e grava na segunda vez', async () => {
    const { tasks } = renderInbox({ permissions: DISTRIBUTOR });
    const dialog = await openPriority();
    await tasks.prioritizeTask({
      workspaceId: WORKSPACE_ID,
      taskId: 'run-1.a-1',
      idempotencyKey: 'outra-pessoa',
      priority: 2,
      revision: 1,
    });

    choosePriority(dialog, '0');
    fireEvent.click(confirmButton(dialog));
    const alert = await within(dialog).findByRole('alert');

    expect(alert.textContent).toContain('alterada por outra pessoa');
    expect(alert.textContent).toContain('Prioridade atual: 2');
    fireEvent.click(confirmButton(dialog));
    await waitFor(() => expect(tasks.prioritizations).toHaveLength(3));
    expect(tasks.prioritizations.at(-1)).toMatchObject({
      priority: 0,
      revision: 2,
    });
  });

  it('altera a prioridade, avisa, fecha a janela e lê a caixa de novo', async () => {
    const { tasks } = renderInbox({ permissions: DISTRIBUTOR });
    const dialog = await openPriority();
    expect(confirmButton(dialog).disabled).toBe(true);

    choosePriority(dialog, '0');
    fireEvent.click(confirmButton(dialog));

    expect(
      await screen.findByText(
        'Revisar contrato: prioridade alterada para 0 (a mais alta).',
      ),
    ).toBeTruthy();
    expect(tasks.prioritizations).toEqual([
      {
        workspaceId: WORKSPACE_ID,
        taskId: 'run-1.a-1',
        idempotencyKey: expect.any(String),
        priority: 0,
        revision: 1,
      },
    ]);
    await waitFor(() =>
      expect(
        within(row(/Revisar contrato/)).getByText('0 (a mais alta)'),
      ).toBeTruthy(),
    );
    await waitFor(() =>
      expect(
        screen.queryByRole('dialog', { name: /Alterar prioridade/ }),
      ).toBeNull(),
    );
    expect(tasks.myListings).toHaveLength(2);
  });

  it('mostra na janela a recusa do serviço e a esquece ao abrir de novo', async () => {
    const tasks = seededTasks();
    tasks.failNext(
      'prioritizeTask',
      taskRefusal({ status: 409, code: 'task_closed' }),
    );
    renderInbox({ tasks, permissions: DISTRIBUTOR });
    const dialog = await openPriority();

    choosePriority(dialog, '10');
    fireEvent.click(confirmButton(dialog));

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Revisar contrato: Esta tarefa já foi decidida ou fechada. Atualize a lista para ver as abertas.',
    );
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));
    const reopened = await openPriority();
    expect(within(reopened).queryByRole('alert')).toBeNull();
    expect(tasks.prioritizations).toHaveLength(1);
  });

  it('trava a janela enquanto o pedido está a caminho', async () => {
    const tasks = seededTasks();
    let release: () => void = () => undefined;
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });
    const { prioritizeTask } = tasks;
    vi.spyOn(tasks, 'prioritizeTask').mockImplementation(async (asked) => {
      await gate;
      return prioritizeTask(asked);
    });
    renderInbox({ tasks, permissions: DISTRIBUTOR });
    const dialog = await openPriority();

    choosePriority(dialog, '1');
    fireEvent.click(confirmButton(dialog));

    await waitFor(() => expect(confirmButton(dialog).disabled).toBe(true));
    expect(tasks.prioritizations).toEqual([]);
    release();
    expect(
      await screen.findByText('Revisar contrato: prioridade alterada para 1.'),
    ).toBeTruthy();
  });

  it('só com tasks:assign, oferece a ação', async () => {
    renderInbox({ permissions: ['tasks:read', 'tasks:assign'] });

    await screen.findByText('2 tarefas abertas');

    expect(screen.getByRole('button', { name: ACTION })).toBeTruthy();
  });

  it('sem tasks:assign, mostra a prioridade sem a ação', async () => {
    renderInbox({ permissions: ['tasks:read', 'tasks:complete'] });

    await screen.findByText('2 tarefas abertas');

    expect(row(/Revisar contrato/).textContent).toContain('5 (padrão)');
    expect(screen.queryByRole('button', { name: ACTION })).toBeNull();
  });
});

describe('TaskInbox: filtro pela prioridade', () => {
  it('mostra só as tarefas da prioridade escolhida e volta a todas', async () => {
    renderInbox({ tasks: tasksOfEachPriority() });

    await filterBy('0');

    expect(
      screen.getByText('2 tarefas abertas, 1 com a prioridade 0 (a mais alta)'),
    ).toBeTruthy();
    expect(row(/Revisar contrato/)).toBeTruthy();
    expect(screen.queryByText('Atender chamado')).toBeNull();

    await filterBy(ALL);

    expect(screen.getByText('2 tarefas abertas')).toBeTruthy();
    expect(row(/Atender chamado/)).toBeTruthy();
  });

  it('diz quando nenhuma tarefa lida tem a prioridade, sem esconder o pedido da página seguinte', async () => {
    const tasks = tasksOfEachPriority();
    tasks.setPageSize(1);
    renderInbox({ tasks });

    await filterBy('5');

    expect(
      screen.getByText('Nenhuma das tarefas lidas tem esta prioridade.'),
    ).toBeTruthy();
    fireEvent.click(
      screen.getByRole('button', { name: 'Carregar mais tarefas' }),
    );
    await waitFor(() => expect(row(/Atender chamado/)).toBeTruthy());
    expect(screen.queryByText(STEP)).toBeNull();
  });
});
