import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { failed } from '@/shared/api/api-result';
import type { ActivityEntryData } from '@/shared/api/card-extras-contract';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeTaskApi } from '@/shared/api/task-api-fake';

import { TaskHistory } from './task-history';

const VIEWER = {
  personId: 'p-1',
  roles: null,
  completes: true,
  assigns: false,
};

const SESSION: Session = {
  status: 'ready',
  user: null,
  permissions: new Set(['tasks:read']),
  activeWorkspace: { id: 'w-1', name: 'Jurídico', permissions: [] },
  reload: () => undefined,
};

function entry(eventId: string, type: string, actor = 'system') {
  return {
    eventId,
    type,
    occurredAt: '2026-12-10T09:30:00Z',
    actor,
    correlationId: 'c-1',
    causationId: null,
    body: {},
  } satisfies ActivityEntryData;
}

function setup(entries: readonly ActivityEntryData[]) {
  const tasks = fakeTaskApi();
  tasks.setActivity('run-1.a-1', entries);
  const listActivity = vi.spyOn(tasks, 'listActivity');
  render(
    <SessionProvider value={SESSION}>
      <PanelApiProvider value={{ tasks } as unknown as PanelApi}>
        <TaskHistory taskId="run-1.a-1" viewer={VIEWER} directory={null} />
      </PanelApiProvider>
    </SessionProvider>,
  );
  return { tasks, listActivity };
}

function openHistory() {
  const details = screen.getByText('Histórico').closest('details');
  (details as HTMLDetailsElement).open = true;
  fireEvent(details as HTMLElement, new Event('toggle'));
}

describe('TaskHistory', () => {
  it('não lê o histórico enquanto está recolhido', () => {
    const { listActivity } = setup([entry('e-1', 'task.opened.v1')]);

    expect(listActivity).not.toHaveBeenCalled();
  });

  it('mostra o carregando e depois os registros com o texto em português e quem agiu', async () => {
    setup([
      entry('e-2', 'task.claimed.v1', 'p-1'),
      entry('e-1', 'task.opened.v1'),
    ]);

    openHistory();

    expect(await screen.findByText('Tarefa assumida')).toBeTruthy();
    expect(screen.getByText('Tarefa aberta')).toBeTruthy();
    expect(screen.getByText(/por Você/)).toBeTruthy();
    expect(screen.getByText(/por Sistema/)).toBeTruthy();
  });

  it('mostra o vazio quando a tarefa ainda não tem registro', async () => {
    setup([]);

    openHistory();

    expect(await screen.findByText('Nenhum registro ainda.')).toBeTruthy();
  });

  it('mostra o erro e lê de novo quando a pessoa pede', async () => {
    const { tasks } = setup([entry('e-1', 'task.opened.v1')]);
    tasks.failNext('listActivity', failed({ kind: 'server' }));

    openHistory();

    expect(await screen.findByRole('alert')).toBeTruthy();
    fireEvent.click(
      screen.getByRole('button', { name: 'Ler o histórico de novo' }),
    );
    expect(await screen.findByText('Tarefa aberta')).toBeTruthy();
  });

  it('traz a página seguinte e mostra o erro dela mantendo o que já foi lido', async () => {
    const { tasks } = setup(
      Array.from({ length: 25 }, (_, index) =>
        entry(`e-${index}`, 'task.claimed.v1'),
      ),
    );
    openHistory();
    await waitFor(() =>
      expect(screen.getAllByText('Tarefa assumida')).toHaveLength(20),
    );
    tasks.failNext('listActivity', failed({ kind: 'server' }));

    fireEvent.click(
      screen.getByRole('button', { name: 'Ver registros mais antigos' }),
    );
    expect(await screen.findByRole('alert')).toBeTruthy();
    expect(screen.getAllByText('Tarefa assumida')).toHaveLength(20);

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    await waitFor(() =>
      expect(screen.getAllByText('Tarefa assumida')).toHaveLength(25),
    );
  });
});
