import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';
import { type FakeCaller, taskRefusal } from '@/shared/api/task-api-fake-rules';
import { ANY_MEMBER } from '@/shared/api/task-candidates-contract';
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

function changeDestination(dialog: HTMLElement, value: string) {
  fireEvent.change(within(dialog).getByLabelText('Para quem'), {
    target: { value },
  });
}

/** A caixa de um candidato do espaço, quando a lista dele já foi lida. */
function candidateBox(dialog: HTMLElement, name: string): Promise<HTMLElement> {
  return within(dialog).findByRole('checkbox', { name });
}

function confirmButton(dialog: HTMLElement): HTMLButtonElement {
  const confirm = within(dialog).getByRole('button', { name: 'Reatribuir' });
  return confirm as HTMLButtonElement;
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

describe('TaskInbox: candidatos, posse e prazo', () => {
  it('mostra cada candidato pelo nome, a pessoa logada como você e quem assumiu pelo nome', async () => {
    renderInbox({
      tasks: fakeTaskApi(
        [
          fakeTask({
            taskId: 'run-1.a-1',
            stepName: 'Aprovar compra',
            candidates: [{ kind: 'role', id: 'r-dir' }],
            claim: { personId: 'person-2', claimedAt: PAST },
          }),
          fakeTask({
            taskId: 'run-2.a-1',
            stepName: 'Conferir nota',
            candidates: [
              { kind: 'group', id: 'g-tax' },
              { kind: 'person', id: ME },
              { kind: 'unit', id: 'g-south' },
            ],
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
    expect(row(/Conferir nota/).textContent).toContain(
      'Grupo Fiscal, Você, Unidade Filial Sul',
    );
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
  it('reatribui a vários candidatos do espaço, avisa e tira da caixa a tarefa que deixou de ser da pessoa', async () => {
    const { tasks } = renderInbox({ permissions: ALL_TASK_PERMISSIONS });
    const dialog = await openReassign('Revisar contrato');

    changeDestination(dialog, 'chosen');
    expect(confirmButton(dialog).disabled).toBe(true);
    for (const name of ['Bruno', 'Financeiro', 'Fiscal', 'Filial Sul']) {
      fireEvent.click(await candidateBox(dialog, name));
    }
    fireEvent.click(confirmButton(dialog));

    expect(
      await screen.findByText('Revisar contrato: tarefa reatribuída.'),
    ).toBeTruthy();
    expect(tasks.assignments[0]).toMatchObject({
      taskId: 'run-1.a-1',
      candidates: [
        { kind: 'person', id: 'person-2' },
        { kind: 'role', id: 'r-fin' },
        { kind: 'group', id: 'g-tax' },
        { kind: 'unit', id: 'g-south' },
      ],
    });
    await waitFor(() =>
      expect(screen.queryByRole('dialog', { name: /Reatribuir/ })).toBeNull(),
    );
    expect(await screen.findByText('1 tarefa aberta')).toBeTruthy();
  });

  it('reatribui a qualquer membro a tarefa que era de um papel', async () => {
    const tasks = fakeTaskApi(
      [
        fakeTask({
          stepName: 'Revisar contrato',
          candidates: [{ kind: 'role', id: 'r-dir' }],
        }),
      ],
      { caller: { ...DIRECTOR, assigns: true } },
    );
    renderInbox({ tasks, permissions: ALL_TASK_PERMISSIONS });
    const dialog = await openReassign('Revisar contrato');

    changeDestination(dialog, 'anyone');
    fireEvent.click(confirmButton(dialog));
    await screen.findByText('Revisar contrato: tarefa reatribuída.');

    expect(tasks.assignments[0]?.candidates).toEqual([ANY_MEMBER]);
    await waitFor(() =>
      expect(row(/Revisar contrato/).textContent).toContain('Qualquer membro'),
    );
  });

  it('diz na janela quem não participa mais do espaço', async () => {
    const tasks = seededTasks();
    const fields = [{ name: 'person-2', message: 'Não participa.' }];
    tasks.failNext(
      'assignTask',
      taskRefusal({ status: 422, code: 'assignee_not_member', fields }),
    );
    renderInbox({ tasks, permissions: ALL_TASK_PERMISSIONS });
    const dialog = await openReassign('Revisar contrato');

    changeDestination(dialog, 'chosen');
    fireEvent.click(await candidateBox(dialog, 'Bruno'));
    fireEvent.click(confirmButton(dialog));

    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Revisar contrato: Uma das pessoas escolhidas não participa mais deste espaço. Tire-a da escolha e tente de novo. Fora do espaço: Bruno.',
    );
    const box = await candidateBox(dialog, 'Bruno');
    expect(box.getAttribute('aria-invalid')).toBe('true');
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

  it('com tasks:assign, decide a tarefa pela qual o task diz que a pessoa responde', async () => {
    renderInbox({
      tasks: oneTask({ candidates: [{ kind: 'role', id: 'r-dir' }] }),
      permissions: ALL_TASK_PERMISSIONS,
    });

    expect(
      await screen.findByRole('button', { name: 'Decidir: Revisar contrato' }),
    ).toBeTruthy();
    expect(button('Reatribuir: Revisar contrato')).toBeTruthy();
  });
});
