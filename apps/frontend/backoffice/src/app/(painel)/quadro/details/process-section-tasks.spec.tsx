import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import {
  fakeRun,
  fakeRunApi,
  fakeTimelineEntry,
} from '@/shared/api/run-api-fake';
import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';
import { ANY_MEMBER } from '@/shared/api/task-candidates-contract';

import type { BoardCard } from '../model/board';
import { ProcessSection } from './process-section';
import {
  ALL_PROCESS_PERMISSIONS,
  fakeProcessCommands,
  openDecision,
  type ProcessCommandsFake,
  renderProcessScreen,
} from './process-section-test-kit';

const RESERVED: BoardCard = {
  id: 'card-1',
  title: 'Pedido de compra',
  run: { runId: 'run-1', startPending: false },
};

interface SectionParams {
  readonly commands?: ProcessCommandsFake;
  readonly onOpenCard?: (cardId: string) => void;
  readonly onAnnounce?: (text: string) => void;
}

function section(params: SectionParams = {}) {
  const {
    commands = fakeProcessCommands(),
    onOpenCard = vi.fn(),
    onAnnounce = vi.fn(),
  } = params;
  return (
    <ProcessSection
      card={RESERVED}
      commands={commands}
      onOpenCard={onOpenCard}
      onAnnounce={onAnnounce}
    />
  );
}

describe('ProcessSection: a tarefa da etapa', () => {
  it('aguardando a decisão, mostra a causa e a última mudança, e decide a etapa pelo task', async () => {
    const runs = fakeRunApi([fakeRun()]);
    runs.setTimeline('run-1', [
      fakeTimelineEntry({
        eventId: 'e-2',
        type: 'task.dispatched.v1',
        body: { stepName: 'Revisar contrato' },
      }),
    ]);
    const tasks = fakeTaskApi([fakeTask()]);
    const onAnnounce = vi.fn();
    renderProcessScreen({ runs, tasks, children: section({ onAnnounce }) });

    expect(await screen.findByText('Aguardando sua decisão')).toBeTruthy();
    expect(
      screen.getByText('A etapa "Revisar contrato" espera uma pessoa decidir.'),
    ).toBeTruthy();
    expect(
      screen.getAllByText(/Etapa "Revisar contrato" à espera de uma pessoa/),
    ).not.toHaveLength(0);
    await openDecision();
    fireEvent.click(screen.getByRole('button', { name: 'Concluir etapa' }));

    await waitFor(() =>
      expect(onAnnounce).toHaveBeenCalledWith(
        'Decisão gravada. O processo segue em instantes.',
      ),
    );
    expect(tasks.decisions).toMatchObject([
      { taskId: 'run-1.a-1', action: 'complete' },
    ]);
  });

  it('sem tasks:complete, diz quem decide e não oferece decidir nem delegar', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      permissions: ['executions:read'],
      children: section(),
    });

    expect(await screen.findByText('Aguardando decisão')).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Decidir a etapa' }),
    ).toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Delegar a um cartão filho' }),
    ).toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Pausar processo' }),
    ).toBeNull();
  });

  it('mostra quem responde pela etapa, com quem ela está e o prazo', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      tasks: fakeTaskApi([fakeTask({ dueAt: '2999-01-01T12:00:00.000Z' })]),
      children: section(),
    });

    expect(
      await screen.findByText(/Responde: Qualquer membro · Com: Ninguém/),
    ).toBeTruthy();
    expect(
      await screen.findByRole('button', { name: 'Decidir a etapa' }),
    ).toBeTruthy();
  });

  it('não oferece decidir a etapa que está com outra pessoa nem a vencida', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      tasks: fakeTaskApi([
        fakeTask({
          claim: { personId: 'p-2', claimedAt: '2000-01-01T12:00:00.000Z' },
          dueAt: '2000-01-01T12:00:00.000Z',
        }),
      ]),
      children: section(),
    });

    expect(await screen.findByText('Vencida')).toBeTruthy();
    expect(screen.getByText(/Com: Outra pessoa/)).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Decidir a etapa' }),
    ).toBeNull();
    expect(
      screen.getByRole('button', { name: 'Delegar a um cartão filho' }),
    ).toBeTruthy();
  });

  it('pausado, mostra decidir e delegar desabilitados na etapa de quem responde, até a retomada', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun({ lifecycle: 'paused' })]),
      tasks: fakeTaskApi([fakeTask({ state: 'blocked' })]),
      children: section(),
    });

    const decide = (await screen.findByRole('button', {
      name: 'Decidir a etapa',
    })) as HTMLButtonElement;
    const delegate = screen.getByRole('button', {
      name: 'Delegar a um cartão filho',
    }) as HTMLButtonElement;
    expect(decide.disabled).toBe(true);
    expect(delegate.disabled).toBe(true);
  });

  it('diz que a etapa é de outra pessoa quando o task não mostra a tarefa', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      tasks: fakeTaskApi(),
      children: section(),
    });

    expect(
      await screen.findByText(
        'Esta etapa é de outra pessoa, ou de um papel, grupo, cargo ou unidade de que você não faz parte neste espaço.',
      ),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Decidir a etapa' }),
    ).toBeNull();
  });

  it('mostra a falha da leitura da tarefa da etapa', async () => {
    const tasks = fakeTaskApi([fakeTask()]);
    tasks.failNext('viewTask', failed({ kind: 'server', status: 500 }));
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      tasks,
      children: section(),
    });

    expect(
      await screen.findByText(
        'O servidor encontrou um problema. Tente de novo em instantes.',
      ),
    ).toBeTruthy();
  });

  it('com tasks:assign, reatribui a etapa pelo cartão e avisa', async () => {
    const tasks = fakeTaskApi([fakeTask()]);
    const onAnnounce = vi.fn();
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      tasks,
      permissions: [...ALL_PROCESS_PERMISSIONS, 'tasks:assign'],
      children: section({ onAnnounce }),
    });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Reatribuir a etapa' }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Reatribuir: Revisar contrato',
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Reatribuir' }));

    await waitFor(() =>
      expect(onAnnounce).toHaveBeenCalledWith(
        'Revisar contrato: tarefa reatribuída.',
      ),
    );
    expect(tasks.assignments[0]).toMatchObject({
      taskId: 'run-1.a-1',
      candidates: [ANY_MEMBER],
    });
  });

  it('com a tarefa mudada por outra pessoa, relê a execução e não anuncia nada', async () => {
    const tasks = fakeTaskApi([fakeTask()]);
    const runs = fakeRunApi([fakeRun()]);
    const viewRun = vi.spyOn(runs, 'viewRun');
    const onAnnounce = vi.fn();
    renderProcessScreen({
      runs,
      tasks,
      permissions: [...ALL_PROCESS_PERMISSIONS, 'tasks:assign'],
      children: section({ onAnnounce }),
    });
    fireEvent.click(
      await screen.findByRole('button', { name: 'Reatribuir a etapa' }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Reatribuir: Revisar contrato',
    });
    await tasks.prioritizeTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
      idempotencyKey: 'outra-pessoa',
      priority: 1,
      revision: 1,
    });
    const readsBefore = viewRun.mock.calls.length;

    fireEvent.click(within(dialog).getByRole('button', { name: 'Reatribuir' }));

    expect(
      await within(dialog).findByText(/alterada por outra pessoa/),
    ).toBeTruthy();
    await waitFor(() =>
      expect(viewRun.mock.calls.length).toBeGreaterThan(readsBefore),
    );
    expect(onAnnounce).not.toHaveBeenCalled();
  });

  it('sem tasks:assign, não oferece reatribuir a etapa', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      children: section(),
    });

    expect(
      await screen.findByRole('button', { name: 'Decidir a etapa' }),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Reatribuir a etapa' }),
    ).toBeNull();
  });

  it('com a permissão, mas sem responder pela etapa, não diz que a decisão é sua', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      tasks: fakeTaskApi(),
      children: section(),
    });

    expect(await screen.findByText('Aguardando decisão')).toBeTruthy();
    expect(
      screen.getByText(
        'A etapa é de outra pessoa, ou de um papel, grupo, cargo ou unidade de que você não faz parte: quem responde por ela decide.',
      ),
    ).toBeTruthy();
    expect(screen.queryByText('Aguardando sua decisão')).toBeNull();
  });

  it('delega a etapa a um cartão filho e abre o filho', async () => {
    const commands = fakeProcessCommands();
    const onOpenCard = vi.fn();
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      children: section({ commands, onOpenCard }),
    });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Delegar a um cartão filho' }),
    );
    fireEvent.click(
      await screen.findByRole('button', { name: 'Criar cartão filho' }),
    );

    await waitFor(() => expect(onOpenCard).toHaveBeenCalledWith('child-1'));
    expect(commands.delegateTask).toHaveBeenCalledWith({
      cardId: 'card-1',
      taskId: 'run-1.a-1',
    });
  });

  it('sem responder pela etapa e sem tasks:assign, não oferece delegá-la', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      tasks: fakeTaskApi(),
      children: section(),
    });

    expect(
      await screen.findByText(
        'Esta etapa é de outra pessoa, ou de um papel, grupo, cargo ou unidade de que você não faz parte neste espaço.',
      ),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Delegar a um cartão filho' }),
    ).toBeNull();
  });

  it('mostra cada item do "para cada" como uma etapa em curso própria, com o item e a decisão dele', async () => {
    const itemStep = {
      activationId: 'token-1',
      step: 'check',
      stepName: 'Conferir volume',
      waiting: 'person' as const,
      milestone: null,
    };
    const run = fakeRun({
      activations: [
        { ...itemStep, taskId: 'run-1.a-1', item: { index: 0, value: 'A' } },
        { ...itemStep, taskId: 'run-1.a-2', item: { index: 1, value: 'B' } },
      ],
    });
    const itemTask = {
      step: 'check',
      stepName: 'Conferir volume',
      nodeKind: 'for-each',
    };
    renderProcessScreen({
      runs: fakeRunApi([run]),
      tasks: fakeTaskApi([
        fakeTask({
          ...itemTask,
          taskId: 'run-1.a-1',
          item: { index: 0, value: 'A' },
        }),
        fakeTask({
          ...itemTask,
          taskId: 'run-1.a-2',
          item: { index: 1, value: 'B' },
        }),
      ]),
      children: section(),
    });

    const first = (await screen.findByText('Item 1: A')).closest('li');
    const second = screen.getByText('Item 2: B').closest('li');

    expect(first).not.toBe(second);
    expect(
      within(first as HTMLElement).getByText('Conferir volume'),
    ).toBeTruthy();
    expect(
      await within(second as HTMLElement).findByRole('button', {
        name: 'Decidir a etapa',
      }),
    ).toBeTruthy();
    expect(
      await screen.findAllByRole('button', { name: 'Decidir a etapa' }),
    ).toHaveLength(2);
  });

  it('mostra cada instância da etapa que se repete, com o item e a decisão dela', async () => {
    const step = {
      step: 'quote',
      stepName: 'Cotar',
      waiting: 'person' as const,
      milestone: null,
    };
    const first = {
      mode: 'parallel',
      number: 1,
      total: 2,
      item: 'Gráfica Sul',
    } as const;
    const second = { ...first, number: 2, item: 'Papelaria' } as const;
    const run = fakeRun({
      activations: [
        {
          ...step,
          activationId: 'a-1',
          taskId: 'run-1.a-1',
          repetition: first,
        },
        {
          ...step,
          activationId: 'a-2',
          taskId: 'run-1.a-2',
          repetition: second,
        },
      ],
    });
    const task = { step: 'quote', stepName: 'Cotar' };
    renderProcessScreen({
      runs: fakeRunApi([run]),
      tasks: fakeTaskApi([
        fakeTask({ ...task, taskId: 'run-1.a-1', repetition: first }),
        fakeTask({ ...task, taskId: 'run-1.a-2', repetition: second }),
      ]),
      children: section(),
    });

    const own = (
      await screen.findByText('Instância 2 de 2: Papelaria')
    ).closest('li') as HTMLElement;
    fireEvent.click(
      await within(own).findByRole('button', { name: 'Decidir a etapa' }),
    );

    const dialog = await screen.findByRole('dialog');
    expect(
      within(dialog).getByText('Instância 2 de 2: Papelaria'),
    ).toBeTruthy();
    expect(screen.getByText('Instância 1 de 2: Gráfica Sul')).toBeTruthy();
  });

  it('com tasks:assign, oferece delegar a etapa de outra pessoa, sem dizer que a decisão é sua', async () => {
    renderProcessScreen({
      runs: fakeRunApi([fakeRun()]),
      tasks: fakeTaskApi([
        fakeTask({ candidates: [{ kind: 'person', id: 'p-2' }] }),
      ]),
      permissions: [...ALL_PROCESS_PERMISSIONS, 'tasks:assign'],
      children: section(),
    });

    expect(
      await screen.findByRole('button', { name: 'Reatribuir a etapa' }),
    ).toBeTruthy();
    expect(
      screen.getByRole('button', { name: 'Delegar a um cartão filho' }),
    ).toBeTruthy();
    expect(screen.getByText('Aguardando decisão')).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Decidir a etapa' }),
    ).toBeNull();
  });
});
