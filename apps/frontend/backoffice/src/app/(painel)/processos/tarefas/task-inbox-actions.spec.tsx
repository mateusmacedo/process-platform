import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';
import { type FakeCaller, taskRefusal } from '@/shared/api/task-api-fake-rules';
import type { TaskData } from '@/shared/api/task-contract';

import {
  ME,
  renderInbox,
  row,
  seededTasks,
  WORKSPACE_ID,
} from './task-inbox-test-kit';

const PAST = '2000-01-01T12:00:00.000Z';
const FUTURE = '2999-01-01T12:00:00.000Z';
const DIRECTOR: FakeCaller = { personId: ME, roles: ['r-dir'], assigns: false };
const ALL_TASK_PERMISSIONS = ['tasks:read', 'tasks:complete', 'tasks:assign'];

function oneTask(overrides: Partial<TaskData>) {
  return fakeTaskApi(
    [fakeTask({ stepName: 'Revisar contrato', ...overrides })],
    { caller: DIRECTOR },
  );
}

function button(name: string): HTMLElement | null {
  return screen.queryByRole('button', { name });
}

async function openReassign(step: string): Promise<HTMLElement> {
  fireEvent.click(
    await screen.findByRole('button', { name: `Reatribuir: ${step}` }),
  );
  return screen.findByRole('dialog', { name: `Reatribuir: ${step}` });
}

describe('TaskInbox: assumir e devolver', () => {
  it('assume a tarefa livre, avisa e mostra que ela ficou com a pessoa', async () => {
    const { tasks } = renderInbox();

    fireEvent.click(
      await screen.findByRole('button', { name: 'Assumir: Revisar contrato' }),
    );

    expect(
      await screen.findByText(
        'Revisar contrato: tarefa assumida. Ela fica com você até decidir ou devolver.',
      ),
    ).toBeTruthy();
    expect(tasks.claims[0]).toMatchObject({
      workspaceId: WORKSPACE_ID,
      taskId: 'run-1.a-1',
    });
    expect(tasks.claims[0]?.idempotencyKey).toEqual(expect.any(String));
    await waitFor(() =>
      expect(button('Devolver: Revisar contrato')).toBeTruthy(),
    );
    expect(button('Assumir: Revisar contrato')).toBeNull();
    expect(row(/Revisar contrato/).textContent).toContain('Você');
  });

  it('devolve a tarefa que está com a pessoa', async () => {
    const { tasks } = renderInbox({
      tasks: oneTask({ claim: { personId: ME, claimedAt: PAST } }),
    });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Devolver: Revisar contrato' }),
    );

    expect(
      await screen.findByText(
        'Revisar contrato: tarefa devolvida. Ela volta para quem responde por ela.',
      ),
    ).toBeTruthy();
    expect(tasks.releases).toHaveLength(1);
    await waitFor(() =>
      expect(button('Assumir: Revisar contrato')).toBeTruthy(),
    );
  });

  it('avisa a recusa do serviço e lê a caixa de novo', async () => {
    const tasks = seededTasks();
    tasks.failNext(
      'claimTask',
      taskRefusal({ status: 409, code: 'task_already_claimed' }),
    );
    renderInbox({ tasks });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Assumir: Revisar contrato' }),
    );

    expect((await screen.findByRole('alert')).textContent).toBe(
      'Revisar contrato: Outra pessoa assumiu esta tarefa antes. Atualize a lista para ver quem está com ela.',
    );
    await waitFor(() => expect(tasks.myListings).toHaveLength(2));
  });
});

describe('TaskInbox: responsável, posse e prazo', () => {
  it('mostra o papel pelo nome, a pessoa logada como você e quem assumiu pelo nome', async () => {
    renderInbox({
      tasks: fakeTaskApi(
        [
          fakeTask({
            taskId: 'run-1.a-1',
            stepName: 'Aprovar compra',
            assignee: { kind: 'role', id: 'r-dir' },
            claim: { personId: 'person-2', claimedAt: PAST },
          }),
          fakeTask({
            taskId: 'run-2.a-1',
            stepName: 'Conferir nota',
            assignee: { kind: 'person', id: ME },
          }),
        ],
        { caller: DIRECTOR },
      ),
    });

    await screen.findByText('2 tarefas abertas');
    await waitFor(() =>
      expect(row(/Aprovar compra/).textContent).toContain('Papel Diretoria'),
    );
    expect(row(/Aprovar compra/).textContent).toContain('Bruno');
    expect(row(/Conferir nota/).textContent).toContain('Você');
  });

  it('mostra a tarefa com outra pessoa sem assumir nem decidir', async () => {
    renderInbox({
      tasks: oneTask({ claim: { personId: 'person-2', claimedAt: PAST } }),
    });

    await screen.findByText('1 tarefa aberta');
    await waitFor(() =>
      expect(row(/Revisar contrato/).textContent).toContain('Bruno'),
    );
    expect(button('Assumir: Revisar contrato')).toBeNull();
    expect(button('Decidir: Revisar contrato')).toBeNull();
    expect(button('Devolver: Revisar contrato')).toBeNull();
  });

  it('marca a tarefa vencida e tira assumir e decidir', async () => {
    renderInbox({ tasks: oneTask({ dueAt: PAST }) });

    await screen.findByText('1 tarefa aberta');
    const late = row(/Revisar contrato/);
    expect(within(late).getByText('Vencida')).toBeTruthy();
    expect(late.textContent).toContain('Vencido em');
    expect(button('Assumir: Revisar contrato')).toBeNull();
    expect(button('Decidir: Revisar contrato')).toBeNull();
  });

  it('mostra o prazo que ainda não venceu, com assumir e decidir', async () => {
    renderInbox({ tasks: oneTask({ dueAt: FUTURE }) });

    await screen.findByText('1 tarefa aberta');
    const timed = row(/Revisar contrato/);
    expect(within(timed).queryByText('Vencida')).toBeNull();
    expect(timed.textContent).not.toContain('Sem prazo');
    expect(button('Assumir: Revisar contrato')).toBeTruthy();
    expect(button('Decidir: Revisar contrato')).toBeTruthy();
  });

  it('lê os papéis e os membros do espaço uma vez', async () => {
    const { directoryReads } = renderInbox();

    await screen.findByText('2 tarefas abertas');

    await waitFor(() => expect(directoryReads()).toBe(1));
  });
});

describe('TaskInbox: reatribuir', () => {
  it('reatribui a um papel do espaço e avisa', async () => {
    const { tasks } = renderInbox({ permissions: ALL_TASK_PERMISSIONS });
    const dialog = await openReassign('Revisar contrato');

    fireEvent.change(within(dialog).getByLabelText('Para quem'), {
      target: { value: 'role' },
    });
    const confirm = within(dialog).getByRole('button', { name: 'Reatribuir' });
    expect((confirm as HTMLButtonElement).disabled).toBe(true);
    await within(dialog).findByRole('option', { name: 'Financeiro' });
    fireEvent.change(within(dialog).getByLabelText('Papel'), {
      target: { value: 'r-fin' },
    });
    fireEvent.click(confirm);

    expect(
      await screen.findByText('Revisar contrato: tarefa reatribuída.'),
    ).toBeTruthy();
    expect(tasks.assignments[0]).toMatchObject({
      taskId: 'run-1.a-1',
      assignee: { kind: 'role', id: 'r-fin' },
    });
    await waitFor(() =>
      expect(screen.queryByRole('dialog', { name: /Reatribuir/ })).toBeNull(),
    );
  });

  it('reatribui a uma pessoa e a qualquer membro', async () => {
    const { tasks } = renderInbox({ permissions: ALL_TASK_PERMISSIONS });
    let dialog = await openReassign('Revisar contrato');
    fireEvent.change(within(dialog).getByLabelText('Para quem'), {
      target: { value: 'person' },
    });
    await within(dialog).findByRole('option', { name: 'Bruno' });
    fireEvent.change(within(dialog).getByLabelText('Pessoa'), {
      target: { value: 'person-2' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Reatribuir' }));
    await screen.findByText('Revisar contrato: tarefa reatribuída.');

    dialog = await openReassign('Atender chamado');
    fireEvent.change(within(dialog).getByLabelText('Para quem'), {
      target: { value: 'anyone' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Reatribuir' }));
    await screen.findByText('Atender chamado: tarefa reatribuída.');

    expect(tasks.assignments.map((sent) => sent.assignee)).toEqual([
      { kind: 'person', id: 'person-2' },
      { kind: 'anyone', id: null },
    ]);
  });

  it('mostra na janela a recusa da pessoa que não participa do espaço', async () => {
    const tasks = seededTasks();
    tasks.failNext(
      'assignTask',
      taskRefusal({ status: 422, code: 'assignee_not_member' }),
    );
    renderInbox({ tasks, permissions: ALL_TASK_PERMISSIONS });
    const dialog = await openReassign('Revisar contrato');

    fireEvent.change(within(dialog).getByLabelText('Para quem'), {
      target: { value: 'anyone' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Reatribuir' }));

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Revisar contrato: A pessoa escolhida não participa deste espaço. Escolha outra pessoa ou um papel.',
    );
  });
});

describe('TaskInbox: ações por permissão', () => {
  it('sem tasks:assign, não oferece reatribuir', async () => {
    renderInbox({ permissions: ['tasks:read', 'tasks:complete'] });

    await screen.findByText('2 tarefas abertas');

    expect(button('Assumir: Revisar contrato')).toBeTruthy();
    expect(button('Reatribuir: Revisar contrato')).toBeNull();
  });

  it('só com tasks:assign, reatribui, mas não assume nem decide', async () => {
    renderInbox({ permissions: ['tasks:read', 'tasks:assign'] });

    await screen.findByText('2 tarefas abertas');

    expect(button('Reatribuir: Revisar contrato')).toBeTruthy();
    expect(button('Assumir: Revisar contrato')).toBeNull();
    expect(button('Decidir: Revisar contrato')).toBeNull();
  });

  it('com tasks:assign, decide a tarefa do papel que a lista do espaço diz que a pessoa tem', async () => {
    renderInbox({
      tasks: oneTask({ assignee: { kind: 'role', id: 'r-dir' } }),
      permissions: ALL_TASK_PERMISSIONS,
    });

    expect(
      await screen.findByRole('button', { name: 'Decidir: Revisar contrato' }),
    ).toBeTruthy();
    expect(button('Reatribuir: Revisar contrato')).toBeTruthy();
  });
});
