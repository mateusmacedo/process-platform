import { render, screen } from '@testing-library/react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';

import type { Board } from './model/board';
import { PendingStepsView } from './pending-steps-view';

const BOARD: Board = {
  lanes: [
    {
      id: 'todo',
      title: 'A fazer',
      cards: [{ id: 'card-1', title: 'Contrato Alfa', number: 1 }],
    },
  ],
  archive: [],
  labels: [],
  nextNumber: 2,
  config: { keyPrefix: 'QD' },
};

const NO_FILTER = { filtering: false, matches: () => true };

function sessionWith(permissions: readonly string[]): Session {
  const workspace = { id: 'w-1', name: 'Operações', permissions };
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(permissions),
    workspaces: [workspace],
    activeWorkspace: workspace,
    reload: () => undefined,
  };
}

function renderView(session: Session, boardId = 'board-1'): FakeTaskApi {
  const tasks = fakeTaskApi([
    fakeTask({ boardId: 'board-1', cardId: 'card-1' }),
  ]);
  const api = { tasks } as unknown as PanelApi;
  render(
    <SessionProvider value={session}>
      <PanelApiProvider value={api}>
        <PendingStepsView
          board={BOARD}
          boardId={boardId}
          people={[]}
          filter={NO_FILTER}
          onOpen={vi.fn()}
        />
      </PanelApiProvider>
    </SessionProvider>,
  );
  return tasks;
}

describe('PendingStepsView', () => {
  it('sem tasks:read, explica a permissão que falta e não lê as tarefas', () => {
    const tasks = renderView(sessionWith(['boards:read']));

    expect(
      screen.getByText(
        'Ver as etapas pede a permissão de ver tarefas neste espaço.',
      ),
    ).toBeTruthy();
    expect(tasks.listings).toEqual([]);
  });

  it('com tasks:read, lê as tarefas abertas do quadro e não oferece a decisão', async () => {
    const tasks = renderView(sessionWith(['boards:read', 'tasks:read']));

    expect(
      await screen.findByRole('button', { name: 'Contrato Alfa' }),
    ).toBeTruthy();
    expect(tasks.listings[0]).toEqual({
      workspaceId: 'w-1',
      boardId: 'board-1',
      state: 'open',
    });
    expect(screen.queryByRole('button', { name: /^Decidir/ })).toBeNull();
  });

  it('com tasks:complete, oferece a decisão de cada etapa', async () => {
    renderView(sessionWith(['boards:read', 'tasks:read', 'tasks:complete']));

    expect(
      await screen.findByRole('button', { name: 'Decidir: Revisar contrato' }),
    ).toBeTruthy();
  });

  it('quem administra a plataforma lê e decide sem as permissões do espaço', async () => {
    renderView({ ...sessionWith([]), platformAdmin: true });

    expect(
      await screen.findByRole('button', { name: 'Decidir: Revisar contrato' }),
    ).toBeTruthy();
  });

  it('fora de um quadro do serviço, diz que não há o que ler', () => {
    const tasks = renderView(sessionWith(['tasks:read']), '');

    expect(
      screen.getByText(
        'As etapas aparecem no quadro de um espaço de trabalho.',
      ),
    ).toBeTruthy();
    expect(tasks.listings).toEqual([]);
  });
});
