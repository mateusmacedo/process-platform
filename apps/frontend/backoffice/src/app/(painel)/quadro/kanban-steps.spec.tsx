import {
  cleanup,
  fireEvent,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import type { Session } from '@/core/session/session';
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
} from '@/shared/api/task-api-fake';
import { taskRefusal } from '@/shared/api/task-api-fake-rules';

import {
  detailsPanel,
  renderBoard,
  showView,
  tableCardTitles,
} from './board-screen-test-kit';
import type { Board } from './model/board';
import { boardStorageKey } from './model/workspace';
import { serviceSession } from './service-screen-test-kit';
import { SCREEN_BOARD_ID } from './store/board-seed-test-data';
import { boardViewKey } from './use-board-view';

const TASK_PERMISSIONS = ['tasks:read', 'tasks:complete'];

function stepsBoard(): Board {
  return {
    lanes: [
      {
        id: 'todo',
        title: 'A fazer',
        cards: [
          { id: 'c-1', title: 'Contrato Alfa', number: 1, assigneeId: 'p-ana' },
        ],
      },
      {
        id: 'doing',
        title: 'Em andamento',
        cards: [{ id: 'c-2', title: 'Compra de notebooks', number: 2 }],
      },
    ],
    archive: [],
    labels: [],
    nextNumber: 3,
    config: { keyPrefix: 'QD', people: [{ id: 'p-ana', name: 'Ana' }] },
  };
}

function boardTasks(): FakeTaskApi {
  return fakeTaskApi([
    fakeTask({
      taskId: 'run-1.a-1',
      boardId: SCREEN_BOARD_ID,
      cardId: 'c-1',
      stepName: 'Revisar contrato',
      fields: [{ id: 'f-1', label: 'Parecer', type: 'text', required: true }],
    }),
    fakeTask({
      taskId: 'run-2.a-1',
      boardId: SCREEN_BOARD_ID,
      cardId: 'c-2',
      stepName: 'Escolher fornecedor',
      nodeKind: 'decision',
      resolution: 'choose',
      choices: [
        { id: 'x-1', name: 'Fornecedor A' },
        { id: 'x-2', name: 'Fornecedor B' },
      ],
    }),
    fakeTask({ taskId: 'run-9.a-1', boardId: 'b-outro', cardId: 'c-9' }),
  ]);
}

function sessionWith(extra: readonly string[]): Session {
  const base = serviceSession();
  return { ...base, permissions: new Set([...base.permissions, ...extra]) };
}

interface StepsParams {
  readonly tasks?: FakeTaskApi;
  readonly permissions?: readonly string[];
}

async function renderSteps(params: StepsParams = {}): Promise<FakeTaskApi> {
  const tasks = params.tasks ?? boardTasks();
  await renderBoard({
    board: stepsBoard(),
    tasks,
    session: sessionWith(params.permissions ?? TASK_PERMISSIONS),
  });
  showView('Etapas');
  return tasks;
}

function table(): HTMLElement {
  return screen.getByRole('table', {
    name: 'Etapas pendentes do quadro, uma por linha',
  });
}

describe('ServiceKanbanBoard: visão "Etapas"', () => {
  afterEach(() => {
    localStorage.clear();
  });

  it('lista as tarefas abertas do quadro lidas do serviço, com o cartão, a coluna e o responsável', async () => {
    const tasks = await renderSteps();

    expect(await screen.findByText('2 etapas pendentes')).toBeTruthy();
    expect(tableCardTitles()).toEqual(['Contrato Alfa', 'Compra de notebooks']);
    const first = within(table()).getByRole('row', { name: /Contrato Alfa/ });
    expect(first.textContent).toContain('A fazer');
    expect(first.textContent).toContain('Revisar contrato');
    expect(first.textContent).toContain('Ana');
    expect(tasks.listings.at(-1)).toMatchObject({
      boardId: SCREEN_BOARD_ID,
      state: 'open',
    });
  });

  it('abre o cartão ao acionar o título da linha e devolve o foco a ele ao fechar o painel', async () => {
    await renderSteps();
    const title = await screen.findByRole('button', { name: 'Contrato Alfa' });

    fireEvent.click(title);

    expect(
      within(detailsPanel()).getByLabelText<HTMLInputElement>('Título').value,
    ).toBe('Contrato Alfa');
    fireEvent.click(
      within(detailsPanel()).getByRole('button', {
        name: 'Fechar os detalhes',
      }),
    );
    await waitFor(() => expect(document.activeElement).toBe(title));
  });

  it('aplica a busca da barra do quadro pelo cartão dono da etapa', async () => {
    await renderSteps();
    await screen.findByText('2 etapas pendentes');

    fireEvent.change(screen.getByRole('searchbox'), {
      target: { value: 'notebooks' },
    });

    expect(tableCardTitles()).toEqual(['Compra de notebooks']);
    expect(screen.getByText('1 de 2 etapas pendentes')).toBeTruthy();
  });

  it('decide a tarefa pela rota do serviço e relê a lista', async () => {
    const tasks = await renderSteps();

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Decidir: Escolher fornecedor',
      }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Decidir: Escolher fornecedor',
    });
    fireEvent.change(within(dialog).getByLabelText('Caminho'), {
      target: { value: 'x-2' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Seguir pelo caminho' }),
    );

    expect(
      await screen.findByText(
        'Escolher fornecedor: Decisão gravada. O processo segue em instantes.',
      ),
    ).toBeTruthy();
    expect(tasks.decisions[0]).toMatchObject({
      taskId: 'run-2.a-1',
      action: 'choose',
      exits: ['x-2'],
    });
    await waitFor(() => expect(tableCardTitles()).toEqual(['Contrato Alfa']));
  });

  it('sem tasks:complete, lista as etapas sem oferecer a decisão', async () => {
    await renderSteps({ permissions: ['tasks:read'] });

    await screen.findByText('2 etapas pendentes');
    expect(screen.queryByRole('button', { name: /^Decidir/ })).toBeNull();
  });

  it('sem tasks:read, explica a permissão que falta', async () => {
    const tasks = await renderSteps({ permissions: [] });

    expect(
      screen.getByText(
        'Ver as etapas pede a permissão de ver tarefas neste espaço.',
      ),
    ).toBeTruthy();
    expect(tasks.listings).toEqual([]);
  });

  it('avisa a falha da leitura e lê de novo', async () => {
    const tasks = boardTasks();
    tasks.failNext('listTasks', taskRefusal({ status: 500, code: 'internal' }));
    await renderSteps({ tasks });

    expect(
      await screen.findByText('Não foi possível carregar as etapas do quadro.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByText('2 etapas pendentes')).toBeTruthy();
  });

  it('explica quando nenhum cartão tem etapa pendente', async () => {
    await renderSteps({ tasks: fakeTaskApi() });

    expect(
      await screen.findByText('Nenhuma etapa pendente no quadro.'),
    ).toBeTruthy();
  });

  it('grava a visão como preferência e a retoma ao reabrir o quadro', async () => {
    await renderSteps();
    expect(
      localStorage.getItem(boardViewKey(boardStorageKey(SCREEN_BOARD_ID))),
    ).toContain('"mode":"steps"');

    cleanup();
    await renderBoard({
      board: stepsBoard(),
      tasks: boardTasks(),
      session: sessionWith(TASK_PERMISSIONS),
    });

    expect(await screen.findByText('2 etapas pendentes')).toBeTruthy();
  });
});
