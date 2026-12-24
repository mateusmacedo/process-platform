import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { succeeded } from '@/shared/api/api-result';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';
import type { TaskData } from '@/shared/api/task-contract';
import {
  type DirectoryDetails,
  WorkspaceDirectoryProvider,
} from '@/shared/process/workspace-directory';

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

const PAST = '2000-01-01T12:00:00.000Z';

const SPACE: DirectoryDetails = {
  roles: [{ id: 'r-dir', name: 'Diretoria' }],
  groups: [{ kind: 'group', id: 'g-tax', name: 'Fiscal' }],
  members: [
    { personId: 'p-1', name: 'Ana', roles: ['r-dir'] },
    { personId: 'p-2', name: 'Bruno', roles: [] },
  ],
};

interface WatchedParams {
  readonly seeds: readonly TaskData[];
  readonly permissions: readonly string[];
}

/** A visão com a pessoa `p-1` (papel "Diretoria") e a lista do espaço lida do `access` simulado. */
function renderWatched({ seeds, permissions }: WatchedParams): FakeTaskApi {
  const tasks = fakeTaskApi(seeds, {
    caller: {
      personId: 'p-1',
      roles: ['r-dir'],
      assigns: permissions.includes('tasks:assign'),
    },
  });
  const session: Session = {
    ...sessionWith(permissions),
    user: { displayName: 'Ana', personId: 'p-1' },
  };
  const reader = { workspace: async () => succeeded(SPACE) };
  render(
    <SessionProvider value={session}>
      <PanelApiProvider value={{ tasks } as unknown as PanelApi}>
        <WorkspaceDirectoryProvider source={{ workspaceId: 'w-1', reader }}>
          <PendingStepsView
            board={BOARD}
            boardId="board-1"
            people={[]}
            filter={NO_FILTER}
            onOpen={vi.fn()}
          />
        </WorkspaceDirectoryProvider>
      </PanelApiProvider>
    </SessionProvider>,
  );
  return tasks;
}

function stepRow(name: RegExp): HTMLElement {
  return within(screen.getByRole('table')).getByRole('row', { name });
}

describe('PendingStepsView: responsável, posse e prazo', () => {
  it('mostra quem responde por cada etapa, com quem ela está e o prazo vencido', async () => {
    renderWatched({
      permissions: ['tasks:read'],
      seeds: [
        fakeTask({
          taskId: 'run-1.a-1',
          cardId: 'card-1',
          stepName: 'Aprovar compra',
          candidates: [
            { kind: 'group', id: 'g-tax' },
            { kind: 'role', id: 'r-dir' },
          ],
          claim: { personId: 'p-2', claimedAt: PAST },
        }),
        fakeTask({
          taskId: 'run-1.a-2',
          cardId: 'card-1',
          stepName: 'Conferir nota',
          dueAt: PAST,
        }),
      ],
    });

    await waitFor(() =>
      expect(stepRow(/Aprovar compra/).textContent).toContain(
        'Responde: Grupo Fiscal, Papel Diretoria · Com: Bruno · Prazo: Sem prazo',
      ),
    );
    const late = stepRow(/Conferir nota/);
    expect(late.textContent).toContain(
      'Responde: Qualquer membro · Com: Ninguém',
    );
    expect(within(late).getByText('Vencida')).toBeTruthy();
  });

  it('com tasks:assign, só oferece decidir a etapa de quem responde e que está livre', async () => {
    renderWatched({
      permissions: ['tasks:read', 'tasks:complete', 'tasks:assign'],
      seeds: [
        fakeTask({
          taskId: 'run-1.a-1',
          cardId: 'card-1',
          stepName: 'Minha etapa',
          candidates: [{ kind: 'role', id: 'r-dir' }],
        }),
        fakeTask({
          taskId: 'run-1.a-2',
          cardId: 'card-1',
          stepName: 'Etapa do Bruno',
          candidates: [{ kind: 'person', id: 'p-2' }],
        }),
        fakeTask({
          taskId: 'run-1.a-3',
          cardId: 'card-1',
          stepName: 'Etapa assumida',
          claim: { personId: 'p-2', claimedAt: PAST },
        }),
      ],
    });

    expect(
      await screen.findByRole('button', { name: 'Decidir: Minha etapa' }),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Decidir: Etapa do Bruno' }),
    ).toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Decidir: Etapa assumida' }),
    ).toBeNull();
  });
});

describe('PendingStepsView: reatribuir', () => {
  const MINE = fakeTask({
    taskId: 'run-1.a-1',
    cardId: 'card-1',
    stepName: 'Minha etapa',
    candidates: [{ kind: 'role', id: 'r-dir' }],
  });

  it('com tasks:assign, acrescenta uma pessoa do espaço aos candidatos da etapa e avisa', async () => {
    const tasks = renderWatched({
      permissions: ['tasks:read', 'tasks:assign'],
      seeds: [MINE],
    });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Reatribuir: Minha etapa' }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Reatribuir: Minha etapa',
    });
    fireEvent.click(
      await within(dialog).findByRole('checkbox', { name: 'Bruno' }),
    );
    fireEvent.click(within(dialog).getByRole('button', { name: 'Reatribuir' }));

    expect(
      await screen.findByText('Minha etapa: tarefa reatribuída.'),
    ).toBeTruthy();
    expect(tasks.assignments[0]?.candidates).toEqual([
      { kind: 'role', id: 'r-dir' },
      { kind: 'person', id: 'p-2' },
    ]);
    expect(
      screen.queryByRole('button', { name: 'Decidir: Minha etapa' }),
    ).toBeNull();
  });

  it('sem tasks:assign, não oferece reatribuir', async () => {
    renderWatched({
      permissions: ['tasks:read', 'tasks:complete'],
      seeds: [MINE],
    });

    expect(
      await screen.findByRole('button', { name: 'Decidir: Minha etapa' }),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Reatribuir: Minha etapa' }),
    ).toBeNull();
  });
});
