import { act, fireEvent, render, screen } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { failed } from '@/shared/api/api-result';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import type { TaskApi } from '@/shared/api/task-api';
import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';
import { PURCHASE_DATA } from '@/shared/api/task-brief-test-kit';
import type { TaskData } from '@/shared/api/task-contract';

import { TEST_WORKSPACE_ID, testSession } from './process-providers-test-kit';
import { TaskProcessDataSection } from './task-process-data';

const NO_DATA = 'Esta tarefa não traz dados do processo.';
const RETRY = 'Tentar carregar os dados de novo';
const SEE_ALL = 'Veja todos na execução';

/** A tarefa como a lista a traz, sem os dados do processo. */
const LISTED = fakeTask({ runId: 'run-7', stepName: 'Aprovar compra' });
const DETAILED: TaskData = { ...LISTED, processData: PURCHASE_DATA };

interface SectionParams {
  readonly api: TaskApi;
  readonly task?: TaskData;
  readonly permissions?: readonly string[];
}

function section({
  api,
  task = LISTED,
  permissions = ['executions:read'],
}: SectionParams) {
  return (
    <SessionProvider value={testSession(TEST_WORKSPACE_ID, permissions)}>
      <PanelApiProvider value={{ tasks: api } as unknown as PanelApi}>
        <TaskProcessDataSection task={task} workspaceId={TEST_WORKSPACE_ID} />
      </PanelApiProvider>
    </SessionProvider>
  );
}

function group(name: string): HTMLElement {
  return screen.getByRole('button', { name });
}

describe('TaskProcessDataSection', () => {
  it('lê o detalhe da tarefa que veio da lista e abre só a etapa mais recente', async () => {
    const api = fakeTaskApi([DETAILED]);
    render(section({ api }));

    expect(screen.getByText('Carregando os dados do processo…')).toBeDefined();
    const recent = await screen.findByRole('button', { name: 'Cotar preços' });

    expect(recent.getAttribute('aria-expanded')).toBe('true');
    expect(group('Registrar pedido').getAttribute('aria-expanded')).toBe(
      'false',
    );
    expect(screen.getByText('20/12/2026')).toBeDefined();
    expect(screen.queryByText('Notebook')).toBeNull();
  });

  it('abre e recolhe uma etapa pelo nome dela', async () => {
    render(section({ api: fakeTaskApi([DETAILED]) }));
    await screen.findByRole('button', { name: 'Registrar pedido' });

    fireEvent.click(group('Registrar pedido'));
    expect(screen.getByText('Notebook')).toBeDefined();

    fireEvent.click(group('Registrar pedido'));
    expect(screen.queryByText('Notebook')).toBeNull();
  });

  it('usa os dados que a tarefa já trouxe do detalhe e os guarda quando ela volta sem eles', () => {
    const api = fakeTaskApi([DETAILED]);
    const viewTask = vi.spyOn(api, 'viewTask');
    const { rerender } = render(section({ api, task: DETAILED }));
    expect(group('Cotar preços')).toBeDefined();

    rerender(section({ api, task: { ...LISTED, priority: 1 } }));

    expect(group('Cotar preços')).toBeDefined();
    expect(viewTask).not.toHaveBeenCalled();
  });

  it('não lê de novo o detalhe quando um comando devolve a mesma tarefa', async () => {
    const api = fakeTaskApi([DETAILED]);
    const viewTask = vi.spyOn(api, 'viewTask');
    const { rerender } = render(section({ api }));
    await screen.findByRole('button', { name: 'Cotar preços' });

    rerender(section({ api, task: { ...LISTED, priority: 1 } }));

    expect(group('Cotar preços')).toBeDefined();
    expect(viewTask).toHaveBeenCalledTimes(1);
  });

  it('diz que a tarefa antiga não traz dados', async () => {
    render(section({ api: fakeTaskApi([LISTED]) }));

    expect(await screen.findByText(NO_DATA)).toBeDefined();
  });

  it('diz que não há dados quando nenhuma etapa deixou nenhum', () => {
    const processData = { inputs: [], steps: [], omittedFields: 0 };
    render(section({ api: fakeTaskApi([]), task: { ...LISTED, processData } }));

    expect(screen.getByText(NO_DATA)).toBeDefined();
  });

  it('avisa da falha, sem alerta, e lê de novo a pedido', async () => {
    const api = fakeTaskApi([DETAILED]);
    vi.spyOn(api, 'viewTask').mockResolvedValueOnce(
      failed({ kind: 'network' }),
    );
    render(section({ api }));

    const notice = await screen.findByText(/Os dados do processo não/);
    expect(notice.textContent).toBe(
      'Os dados do processo não carregaram. Não foi possível falar com o servidor. Confira a conexão e tente de novo. Você pode decidir mesmo assim.',
    );
    expect(screen.queryByRole('alert')).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: RETRY }));

    expect(
      await screen.findByRole('button', { name: 'Cotar preços' }),
    ).toBeDefined();
    expect(screen.queryByRole('button', { name: RETRY })).toBeNull();
  });

  it('ignora a resposta que chega depois de a janela fechar', async () => {
    const api = fakeTaskApi([DETAILED]);
    const answer = api.viewTask({
      workspaceId: TEST_WORKSPACE_ID,
      taskId: LISTED.taskId,
    });
    vi.spyOn(api, 'viewTask').mockReturnValue(answer);
    const { unmount } = render(section({ api }));

    unmount();
    await act(async () => {
      await answer;
    });

    expect(screen.queryByText('Dados do processo')).toBeNull();
  });
});

describe('TaskProcessDataSection: corte dos dados', () => {
  function cut(omittedFields: number): TaskData {
    const processData = { ...PURCHASE_DATA, omittedFields };
    return { ...LISTED, processData };
  }

  it('conta os campos que ficaram de fora e leva à execução em outra aba', () => {
    render(section({ api: fakeTaskApi([]), task: cut(12) }));

    expect(
      screen.getByText(
        /12 campos ficaram de fora porque os dados passaram do limite\./,
      ),
    ).toBeDefined();
    const link = screen.getByRole('link', { name: SEE_ALL });
    expect(link.getAttribute('href')).toBe(
      '/processos/execucao?run=run-7&espaco=w-1',
    );
    expect(link.getAttribute('target')).toBe('_blank');
  });

  it('escreve no singular o corte de um campo só', () => {
    render(section({ api: fakeTaskApi([]), task: cut(1) }));

    expect(
      screen.getByText(/1 campo ficou de fora porque os dados/),
    ).toBeDefined();
  });

  it('conta o corte mesmo quando nenhum campo coube', () => {
    const processData = { inputs: [], steps: [], omittedFields: 40 };
    render(section({ api: fakeTaskApi([]), task: { ...LISTED, processData } }));

    expect(screen.getByText(/40 campos ficaram de fora/)).toBeDefined();
    expect(screen.queryByText(NO_DATA)).toBeNull();
  });

  it('não oferece a execução a quem não pode vê-la', () => {
    render(section({ api: fakeTaskApi([]), task: cut(12), permissions: [] }));

    expect(screen.getByText(/12 campos ficaram de fora/)).toBeDefined();
    expect(screen.queryByRole('link', { name: SEE_ALL })).toBeNull();
  });
});
