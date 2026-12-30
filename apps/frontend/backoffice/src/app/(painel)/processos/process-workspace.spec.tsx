import { act, fireEvent, render, screen, within } from '@testing-library/react';

import {
  SwitchGuardProvider,
  type SwitchGuardRegistry,
  useSwitchGuards,
} from '@/core/session/switch-guards';
import { failed, succeeded } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import {
  ProcessProviders,
  TEST_WORKSPACE_ID,
} from '@/shared/process/process-providers-test-kit';
import { panelNodeTypes } from './block-catalog-test-kit';
import { sampleProcess } from './model/sample-process';
import { ProcessWorkspace } from './process-workspace';
import { mockReactFlow } from './react-flow-test-setup';
import {
  button,
  canvas,
  draftStatus,
  findCanvasText,
  PUBLISHED_NAME,
  processSelect,
  renderWorkspace,
  settleValidation,
  twoProcesses,
} from './workspace-test-kit';

mockReactFlow();

afterEach(() => {
  window.history.replaceState(null, '', '/');
});

let registry: SwitchGuardRegistry | null = null;

function Probe() {
  registry = useSwitchGuards();
  return null;
}

describe('ProcessWorkspace: abertura', () => {
  it('abre o primeiro processo do serviço, sem criar nenhum na primeira carga', async () => {
    const { api } = await renderWorkspace();

    await findCanvasText('Etapa de compras');
    expect(processSelect().selectedOptions[0].textContent).toBe('Meu processo');
    expect([...processSelect().options].map((item) => item.text)).toEqual([
      'Meu processo',
      PUBLISHED_NAME,
    ]);
    expect(screen.getByText('Rascunho')).toBeTruthy();
    expect(draftStatus()).toBe('Rascunho salvo no servidor.');
    expect(api.summaries()).toHaveLength(2);
    expect(window.location.search).toBe('?processo=p-1');
  });

  it('mostra o selo do processo publicado sem alterações', async () => {
    await renderWorkspace({ lastActive: 'p-2' });

    await findCanvasText('Primeira etapa');
    expect(screen.getByText('Publicada v1')).toBeTruthy();
  });

  it('abre o processo pedido no endereço', async () => {
    await renderWorkspace({ url: '/processos?processo=p-2' });

    expect(processSelect().value).toBe('p-2');
    await findCanvasText('Primeira etapa');
  });

  it('avisa quando o processo do endereço não existe no espaço e abre o primeiro', async () => {
    await renderWorkspace({ url: '/processos?processo=p-9' });

    expect(screen.getByText(/não existe neste espaço/)).toBeTruthy();
    expect(processSelect().value).toBe('p-1');

    fireEvent.click(screen.getByRole('button', { name: 'Close' }));
    expect(screen.queryByText(/não existe neste espaço/)).toBeNull();
  });

  it('avisa quando o processo do endereço está arquivado', async () => {
    const api = fakeProcessApi([
      ...twoProcesses(),
      { name: 'Antigo', archived: true },
    ]);

    await renderWorkspace({ api, url: '/processos?processo=p-3' });

    expect(screen.getByText(/O processo Antigo está arquivado/)).toBeTruthy();
    expect(processSelect().value).toBe('p-1');
  });

  it('volta ao processo aberto por último nesta aba', async () => {
    await renderWorkspace({ lastActive: 'p-2' });

    expect(processSelect().value).toBe('p-2');
  });

  it('diz que não há processo neste espaço e mostra os arquivados', async () => {
    const api = fakeProcessApi(
      twoProcesses().map((seed) => ({ ...seed, archived: true })),
    );

    await renderWorkspace({ api, withEditor: false });

    expect(screen.getByText(/Nenhum processo neste espaço\./)).toBeTruthy();
    expect(button('Arquivados (2)')).toBeTruthy();
  });

  it('diz que não há processo quando o espaço está vazio', async () => {
    await renderWorkspace({ api: fakeProcessApi(), withEditor: false });

    expect(screen.getByText(/Nenhum processo neste espaço\./)).toBeTruthy();
    expect(processSelect().value).toBe('');
  });

  it('mostra a leitura e, quando ela falha, a nova tentativa', async () => {
    const api = fakeProcessApi(twoProcesses());
    api.failNext('listProcesses', failed({ kind: 'network' }));
    await renderWorkspace({ api, waitReady: false });

    expect(screen.getByText('Carregando o editor…')).toBeTruthy();
    expect(
      await screen.findByText('Não foi possível carregar os processos.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    await findCanvasText('Etapa de compras');
  });

  it('mostra a falha ao abrir o processo e abre na nova tentativa', async () => {
    const api = fakeProcessApi(twoProcesses());
    api.failNext('readDraft', failed({ kind: 'timeout' }));
    await renderWorkspace({ api, withEditor: false });

    expect(
      await screen.findByText('Não foi possível abrir o processo.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    await findCanvasText('Etapa de compras');
  });

  it('sem workspace ativo, pede para escolher um espaço', async () => {
    const { api } = await renderWorkspace({
      workspaceId: null,
      waitReady: false,
    });

    expect(
      screen.getByText('Escolha um espaço de trabalho para ver os processos.'),
    ).toBeTruthy();
    expect(api.calls).toEqual([]);
  });
});

describe('ProcessWorkspace: troca de processo', () => {
  it('troca direto quando não há alteração e lembra o aberto', async () => {
    const { lastActive } = await renderWorkspace();

    fireEvent.change(processSelect(), { target: { value: 'p-2' } });

    await findCanvasText('Primeira etapa');
    expect(within(canvas()).queryByText('Etapa de compras')).toBeNull();
    expect(lastActive()).toBe('p-2');
    expect(window.location.search).toBe('?processo=p-2');
  });

  it('não faz nada quando a pessoa escolhe o processo que já está aberto', async () => {
    const { api } = await renderWorkspace();
    const reads = api.calls.filter((call) => call === 'readDraft:p-1').length;

    fireEvent.change(processSelect(), { target: { value: 'p-1' } });

    expect(api.calls.filter((call) => call === 'readDraft:p-1')).toHaveLength(
      reads,
    );
  });

  it('pede confirmação com alteração não salva e cancela sem trocar', async () => {
    await renderWorkspace();
    fireEvent.click(button('Inserir Temporizador'));

    fireEvent.change(processSelect(), { target: { value: 'p-2' } });
    const dialog = await screen.findByRole('dialog', {
      name: 'Alterações não salvas',
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));

    expect(processSelect().value).toBe('p-1');
    expect(within(canvas()).getByText('Temporizador')).toBeTruthy();
  });

  it('troca sem salvar e descarta a alteração', async () => {
    const { api } = await renderWorkspace();
    fireEvent.click(button('Inserir Temporizador'));

    fireEvent.change(processSelect(), { target: { value: 'p-2' } });
    const dialog = await screen.findByRole('dialog', {
      name: 'Alterações não salvas',
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Trocar sem salvar' }),
    );

    expect(processSelect().value).toBe('p-2');
    expect(JSON.stringify(api.draftOf('p-1'))).not.toContain('timer');
  });

  it('salva o rascunho e troca', async () => {
    const { api } = await renderWorkspace();
    fireEvent.click(button('Inserir Temporizador'));

    fireEvent.change(processSelect(), { target: { value: 'p-2' } });
    const dialog = await screen.findByRole('dialog', {
      name: 'Alterações não salvas',
    });
    await act(async () => {
      fireEvent.click(
        within(dialog).getByRole('button', { name: 'Salvar e trocar' }),
      );
    });

    expect(processSelect().value).toBe('p-2');
    expect(JSON.stringify(api.draftOf('p-1'))).toContain('timer');
  });

  it('fica no processo quando o salvamento antes da troca falha', async () => {
    const { api } = await renderWorkspace();
    fireEvent.click(button('Inserir Temporizador'));
    api.failNext('saveDraft', failed({ kind: 'network' }));

    fireEvent.change(processSelect(), { target: { value: 'p-2' } });
    const dialog = await screen.findByRole('dialog', {
      name: 'Alterações não salvas',
    });
    await act(async () => {
      fireEvent.click(
        within(dialog).getByRole('button', { name: 'Salvar e trocar' }),
      );
    });

    expect(processSelect().value).toBe('p-1');
    expect(draftStatus()).toBe(
      'Falha ao salvar o rascunho. A edição continua aqui.',
    );
  });
});

describe('ProcessWorkspace: rascunho na troca de espaço', () => {
  it('segura a troca enquanto o rascunho não está salvo e sabe salvá-lo', async () => {
    const api = fakeProcessApi(twoProcesses());
    api.setNodeTypes(panelNodeTypes());
    render(
      <SwitchGuardProvider>
        <Probe />
        <ProcessProviders processes={api}>
          <ProcessWorkspace sample={sampleProcess} />
        </ProcessProviders>
      </SwitchGuardProvider>,
    );
    await screen.findByRole('button', { name: 'Inserir Temporizador' });
    await findCanvasText('Etapa de compras');
    await settleValidation();
    expect(registry?.pending()).toEqual([]);

    fireEvent.click(button('Inserir Temporizador'));
    const [pending] = registry?.pending() ?? [];
    expect(pending?.hasChanges).toBe(true);

    await act(async () => {
      expect(await pending?.save?.()).toBe(true);
    });

    expect(JSON.stringify(api.draftOf('p-1'))).toContain('timer');
    expect(registry?.pending()).toEqual([]);
  });
});

describe('ProcessWorkspace: responsável da tarefa', () => {
  it('lê os papéis do espaço ativo só quando a tarefa passa a ser de um papel', async () => {
    const people = {
      workspace: vi.fn(async () =>
        succeeded({
          id: TEST_WORKSPACE_ID,
          name: 'Operações',
          permissions: [],
          roles: [{ id: 'r-1', name: 'Diretoria', permissions: [] }],
          members: [],
        }),
      ),
    };
    await renderWorkspace({ people });
    fireEvent.click(button('Inserir Tarefa humana'));
    expect(people.workspace).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText('Responsável'), {
      target: { value: 'role' },
    });

    expect(
      await screen.findByRole('option', { name: 'Diretoria' }),
    ).toBeTruthy();
    expect(people.workspace).toHaveBeenCalledWith(TEST_WORKSPACE_ID);
  });
});
