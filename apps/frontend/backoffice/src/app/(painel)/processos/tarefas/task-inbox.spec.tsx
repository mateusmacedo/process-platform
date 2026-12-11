import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { failed, succeeded } from '@/shared/api/api-result';
import type { BindingApi } from '@/shared/api/binding-api';
import type { BoardApi } from '@/shared/api/board-api';
import type { BoardSummary, CardData } from '@/shared/api/board-contract';
import type { CardApi } from '@/shared/api/card-api';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import type { RunApi } from '@/shared/api/run-api';
import {
  type FakeTaskApi,
  fakeTask,
  fakeTaskApi,
  taskRefusal,
} from '@/shared/api/task-api-fake';

import { TaskInbox } from './task-inbox';
import { TASK_FILTER_STORAGE_KEY } from './use-task-filter';

const WORKSPACE_ID = 'w-1';

const SALES = { id: 'board-1', name: 'Vendas' } as BoardSummary;
const SUPPORT = { id: 'board-2', name: 'Suporte' } as BoardSummary;

function cardOf(id: string, code: string, title: string): CardData {
  return { id, boardId: 'board-1', code, title } as CardData;
}

const CARDS = new Map([
  ['c-1', cardOf('c-1', 'VD-1', 'Contrato Alfa')],
  ['c-2', cardOf('c-2', 'VD-2', 'Compra de notebooks')],
]);

function boardApi(): BoardApi {
  const listBoards: BoardApi['listBoards'] = async () =>
    succeeded({ items: [SALES, SUPPORT], nextCursor: null });
  return { listBoards } as BoardApi;
}

function cardApi(): CardApi {
  const viewCard: CardApi['viewCard'] = async ({ cardId }) => {
    const card = CARDS.get(cardId);
    return card ? succeeded(card) : failed({ kind: 'not-found', status: 404 });
  };
  return { viewCard } as CardApi;
}

function sessionWith(permissions: readonly string[]): Session {
  const workspace = { id: WORKSPACE_ID, name: 'Operações', permissions };
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(permissions),
    workspaces: [workspace],
    activeWorkspace: workspace,
    reload: () => undefined,
  };
}

function seededTasks(): FakeTaskApi {
  return fakeTaskApi([
    fakeTask({
      taskId: 'run-1.a-1',
      boardId: 'board-1',
      cardId: 'c-1',
      processId: 'p-1',
      processVersion: 2,
      stepName: 'Revisar contrato',
      nodeKind: 'approval',
      fields: [{ id: 'f-1', label: 'Parecer', type: 'text', required: true }],
      exceptions: [
        { id: 'e-1', name: 'Documento ilegível', interrupting: true },
      ],
    }),
    fakeTask({
      taskId: 'run-2.a-1',
      boardId: 'board-2',
      cardId: 'c-sumiu',
      stepName: 'Atender chamado',
    }),
  ]);
}

interface RenderParams {
  readonly tasks?: FakeTaskApi;
  readonly permissions?: readonly string[];
}

function renderInbox(params: RenderParams = {}): FakeTaskApi {
  const tasks = params.tasks ?? seededTasks();
  const api: PanelApi = {
    board: boardApi(),
    cards: cardApi(),
    processes: fakeProcessApi([{ id: 'p-1', name: 'Contratos' }]),
    bindings: {} as BindingApi,
    tasks,
    runs: {} as RunApi,
  };
  const permissions = params.permissions ?? ['tasks:read', 'tasks:complete'];
  render(
    <SessionProvider value={sessionWith(permissions)}>
      <PanelApiProvider value={api}>
        <TaskInbox />
      </PanelApiProvider>
    </SessionProvider>,
  );
  return tasks;
}

function row(name: RegExp): HTMLElement {
  return within(screen.getByRole('table')).getByRole('row', { name });
}

async function openDecision(step: string): Promise<HTMLElement> {
  fireEvent.click(
    await screen.findByRole('button', { name: `Decidir: ${step}` }),
  );
  return screen.findByRole('dialog', { name: `Decidir: ${step}` });
}

describe('TaskInbox', () => {
  afterEach(() => {
    localStorage.clear();
  });

  it('lista as tarefas abertas do workspace com o processo, o cartão e o quadro', async () => {
    const tasks = renderInbox();

    expect(screen.getByText('Carregando as tarefas…')).toBeTruthy();
    expect(await screen.findByText('2 tarefas abertas')).toBeTruthy();
    expect(tasks.listings[0]).toEqual({
      workspaceId: WORKSPACE_ID,
      boardId: undefined,
      state: 'open',
    });
    const contract = row(/Revisar contrato/);
    expect(contract.textContent).toContain('Aprovação');
    expect(contract.textContent).toContain('Versão 2');
    expect(
      (
        await within(contract).findByRole('link', {
          name: 'VD-1 Contrato Alfa',
        })
      ).getAttribute('href'),
    ).toBe('/quadro?quadro=board-1&card=VD-1');
    await waitFor(() => expect(contract.textContent).toContain('Contratos'));
    expect(contract.textContent).toContain('Vendas');
    expect(
      await within(row(/Atender chamado/)).findByText('Cartão indisponível'),
    ).toBeTruthy();
  });

  it('filtra pelo quadro no serviço e lembra a escolha neste navegador', async () => {
    const tasks = renderInbox();
    await screen.findByText('2 tarefas abertas');

    fireEvent.change(await screen.findByLabelText('Quadro'), {
      target: { value: 'board-2' },
    });

    expect(await screen.findByText('1 tarefa aberta')).toBeTruthy();
    expect(tasks.listings.at(-1)).toMatchObject({ boardId: 'board-2' });
    expect(localStorage.getItem(TASK_FILTER_STORAGE_KEY)).toBe(
      '{"boardId":"board-2"}',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Limpar filtro' }));
    expect(await screen.findByText('2 tarefas abertas')).toBeTruthy();
  });

  it('diz de onde as tarefas vêm quando não há nenhuma', async () => {
    renderInbox({ tasks: fakeTaskApi() });

    expect(
      await screen.findByText('Nenhuma tarefa esperando decisão.'),
    ).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Ir para o quadro' })).toBeTruthy();
  });

  it('avisa a falha da leitura e lê de novo', async () => {
    const tasks = seededTasks();
    tasks.failNext('listTasks', taskRefusal({ status: 500, code: 'internal' }));
    renderInbox({ tasks });

    expect(
      await screen.findByText('Não foi possível carregar as tarefas.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByText('2 tarefas abertas')).toBeTruthy();
  });

  it('lê a página seguinte quando a pessoa pede', async () => {
    const tasks = seededTasks();
    tasks.setPageSize(1);
    renderInbox({ tasks });

    expect(
      await screen.findByText('1 tarefa aberta lida até aqui'),
    ).toBeTruthy();
    fireEvent.click(
      screen.getByRole('button', { name: 'Carregar mais tarefas' }),
    );

    expect(await screen.findByText('2 tarefas abertas')).toBeTruthy();
    expect(tasks.listings.at(-1)).toMatchObject({ cursor: '1' });
  });

  it('sem tasks:complete, mostra as tarefas sem a decisão', async () => {
    renderInbox({ permissions: ['tasks:read'] });

    await screen.findByText('2 tarefas abertas');
    expect(screen.queryByRole('columnheader', { name: 'Ações' })).toBeNull();
    expect(screen.queryByRole('button', { name: /^Decidir/ })).toBeNull();
  });

  it('pede o campo obrigatório antes de concluir e grava a decisão com o valor', async () => {
    const tasks = renderInbox();
    const dialog = await openDecision('Revisar contrato');

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    );
    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Preencha: Parecer.',
    );
    expect(tasks.decisions).toEqual([]);

    fireEvent.change(within(dialog).getByLabelText(/Parecer/), {
      target: { value: 'De acordo' },
    });
    fireEvent.change(within(dialog).getByLabelText('Observação'), {
      target: { value: ' Sem ressalvas ' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    );

    expect(
      await screen.findByText(
        'Revisar contrato: Decisão gravada. O processo segue em instantes.',
      ),
    ).toBeTruthy();
    expect(tasks.decisions[0]).toMatchObject({
      workspaceId: WORKSPACE_ID,
      taskId: 'run-1.a-1',
      action: 'complete',
      values: { 'f-1': 'De acordo' },
      note: 'Sem ressalvas',
    });
    expect(await screen.findByText('1 tarefa aberta')).toBeTruthy();
  });

  it('aciona a exceção da etapa', async () => {
    const tasks = renderInbox();
    const dialog = await openDecision('Revisar contrato');

    fireEvent.change(within(dialog).getByLabelText('O que fazer'), {
      target: { value: 'raise' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Acionar exceção' }),
    );
    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Escolha a exceção a acionar.',
    );
    fireEvent.change(within(dialog).getByLabelText('Exceção'), {
      target: { value: 'e-1' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Acionar exceção' }),
    );

    await screen.findByText(/Revisar contrato: Decisão gravada\./);
    expect(tasks.decisions[0]).toMatchObject({
      action: 'raise',
      exception: 'e-1',
    });
  });

  it('mostra a recusa anterior do processo e diz que a exceção que não interrompe deixa a etapa aberta', async () => {
    const tasks = fakeTaskApi([
      fakeTask({
        stepName: 'Conferir nota',
        rejection: 'O valor passa do limite da etapa.',
        exceptions: [{ id: 'e-2', name: 'Pedir revisão', interrupting: false }],
      }),
    ]);
    renderInbox({ tasks });
    const dialog = await openDecision('Conferir nota');

    expect(
      within(dialog).getByText(/O valor passa do limite da etapa\./),
    ).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText('O que fazer'), {
      target: { value: 'raise' },
    });
    const option = within(dialog).getByRole('option', {
      name: 'Pedir revisão (abre um caminho a mais, e a etapa continua)',
    });
    expect(option).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText('Exceção'), {
      target: { value: 'e-2' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Acionar exceção' }),
    );

    expect(
      await screen.findByText(
        'Conferir nota: Exceção acionada. A etapa continua aberta, e um caminho a mais começou.',
      ),
    ).toBeTruthy();
  });

  it('mostra na janela a recusa do serviço, com a mesma chave na nova tentativa', async () => {
    const tasks = renderInbox();
    tasks.failNext(
      'decideTask',
      taskRefusal({ status: 409, code: 'run_paused' }),
    );
    const dialog = await openDecision('Revisar contrato');
    fireEvent.change(within(dialog).getByLabelText(/Parecer/), {
      target: { value: 'Ok' },
    });

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    );

    expect(
      await within(dialog).findByText(
        'A execução do processo está pausada: a tarefa só aceita decisão depois da retomada.',
      ),
    ).toBeTruthy();
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    );
    await screen.findByText(/Revisar contrato: Decisão gravada\./);
    const [first, second] = tasks.decisions;
    expect(second?.idempotencyKey).toBe(first?.idempotencyKey);
  });
});
