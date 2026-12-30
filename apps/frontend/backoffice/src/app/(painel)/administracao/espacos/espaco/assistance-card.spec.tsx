import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import {
  createFakeAssistanceApi,
  type FakeAssistanceApi,
} from '@/shared/api/assistance-api-fake';
import { createPanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';

import { AdminProviders } from '../../access-test-kit';
import { AssistanceCard } from './assistance-card';

const SWITCH = 'Ligar a operação assistida neste espaço';

function renderCard(api: FakeAssistanceApi) {
  render(
    <AdminProviders>
      <PanelApiProvider value={{ ...createPanelApi(), assistance: api }}>
        <AssistanceCard workspaceId="w-1" />
      </PanelApiProvider>
    </AdminProviders>,
  );
}

const saveButton = () =>
  screen.getByRole('button', { name: 'Salvar' }) as HTMLButtonElement;

async function loaded(api: FakeAssistanceApi = createFakeAssistanceApi()) {
  renderCard(api);
  await screen.findByRole('checkbox', { name: SWITCH });
  return api;
}

async function enabledApi() {
  const api = createFakeAssistanceApi();
  api.enable('w-1');
  return api;
}

async function withPendingRequest() {
  const api = await enabledApi();
  await api.requestSuggestion({
    workspaceId: 'w-1',
    request: {
      intent: 'describeProcess',
      text: 'Triar',
      answers: [],
      base: {
        processId: 'p-1',
        draftRevision: 1,
        editorChange: 0,
        levelPath: [],
      },
    },
    idempotencyKey: 'k',
  });
  return api;
}

function turnOffAndSave() {
  fireEvent.click(screen.getByRole('checkbox', { name: SWITCH }));
  fireEvent.click(saveButton());
}

describe('AssistanceCard', () => {
  it('mostra o carregamento e depois a configuração desligada', async () => {
    renderCard(createFakeAssistanceApi());

    expect(screen.getByText('Carregando a operação assistida…')).toBeTruthy();
    const check = (await screen.findByRole('checkbox', {
      name: SWITCH,
    })) as HTMLInputElement;
    expect(check.checked).toBe(false);
    expect(saveButton().disabled).toBe(true);
  });

  it('oferece tentar de novo quando a leitura falha', async () => {
    const api = createFakeAssistanceApi();
    vi.spyOn(api, 'readSettings').mockResolvedValueOnce({
      ok: false,
      error: { kind: 'network', message: 'sem rede' },
    });
    renderCard(api);

    expect((await screen.findByRole('alert')).textContent).toContain(
      'sem rede',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByRole('checkbox', { name: SWITCH })).toBeTruthy();
  });

  it('liga só depois de escolher o fornecedor, com a revisão lida', async () => {
    const api = await loaded();
    const change = vi.spyOn(api, 'changeSettings');

    fireEvent.click(screen.getByRole('checkbox', { name: SWITCH }));
    expect(saveButton().disabled).toBe(true);
    fireEvent.change(screen.getByRole('combobox', { name: 'Fornecedor' }), {
      target: { value: 'openai' },
    });
    fireEvent.click(saveButton());

    await waitFor(() => expect(saveButton().disabled).toBe(true));
    expect(change.mock.calls[0]?.[0]).toMatchObject({
      workspaceId: 'w-1',
      enabled: true,
      provider: 'openai',
      revision: 0,
    });
  });

  it('no 412 avisa que outra pessoa mudou e mostra o que vale', async () => {
    const api = await loaded();
    api.enable('w-1');

    fireEvent.click(screen.getByRole('checkbox', { name: SWITCH }));
    fireEvent.change(screen.getByRole('combobox', { name: 'Fornecedor' }), {
      target: { value: 'openai' },
    });
    fireEvent.click(saveButton());

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Outra pessoa mudou a configuração',
    );
    await waitFor(() =>
      expect(
        (
          screen.getByRole('combobox', {
            name: 'Fornecedor',
          }) as HTMLSelectElement
        ).value,
      ).toBe('anthropic'),
    );
  });

  it('pede confirmação para desligar com pedidos em andamento', async () => {
    const api = await loaded(await withPendingRequest());
    const change = vi.spyOn(api, 'changeSettings');

    turnOffAndSave();

    const dialog = await screen.findByRole('dialog');
    expect(dialog.textContent).toContain('1 pedido em andamento');
    expect(change).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Desligar' }));
    await waitFor(() => expect(change).toHaveBeenCalledTimes(1));
  });

  it('desliga sem perguntar quando não há pedido aberto', async () => {
    const api = await loaded(await enabledApi());
    const change = vi.spyOn(api, 'changeSettings');

    turnOffAndSave();

    await waitFor(() => expect(change).toHaveBeenCalledTimes(1));
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(change.mock.calls[0]?.[0].provider).toBe('anthropic');
  });

  it('pede confirmação para desligar sem conseguir conferir os pedidos', async () => {
    const api = await loaded(await enabledApi());
    vi.spyOn(api, 'listOpenSuggestions').mockResolvedValueOnce({
      ok: false,
      error: { kind: 'network', message: 'sem rede' },
    });
    const change = vi.spyOn(api, 'changeSettings');

    turnOffAndSave();

    const dialog = await screen.findByRole('dialog');
    expect(dialog.textContent).toContain(
      'Pode haver pedidos em andamento, e desligar os encerra.',
    );
    expect(change).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Desligar' }));
    await waitFor(() => expect(change).toHaveBeenCalledTimes(1));
    expect(change.mock.calls[0]?.[0].enabled).toBe(false);
  });

  async function withSpend(committedMicrosUsd: number, limit = 10_000_000) {
    const api = await enabledApi();
    api.spend('w-1', {
      limitMicrosUsd: limit,
      committedMicrosUsd,
      month: '2026-12',
    });
    return loaded(api);
  }

  const region = () =>
    screen.getByRole('region', { name: 'Operação assistida' }).textContent ??
    '';
  const spendText = () => region().replace(/\s/g, ' ');
  const WARNING = 'Mais de 80% do teto do mês já foi usado.';

  it('mostra o teto e o gasto do mês em texto e em barra', async () => {
    await withSpend(8_000_000);

    expect(spendText()).toContain(
      'US$ 8,00 de US$ 10,00 (80%) em dezembro de 2026',
    );
    const bar = screen.getByRole('progressbar', {
      name: 'Gasto do mês em relação ao teto',
    });
    expect(bar.getAttribute('aria-valuenow')).toBe('80');
    expect(spendText()).not.toContain(WARNING);
  });

  it('avisa acima de 80% do teto', async () => {
    await withSpend(8_000_001);

    expect(spendText()).toContain(WARNING);
  });

  it('segura a barra em 100% quando o gasto passa do teto', async () => {
    await withSpend(12_000_000);

    expect(spendText()).toContain('(120%)');
    expect(screen.getByRole('progressbar').getAttribute('aria-valuenow')).toBe(
      '100',
    );
  });

  it('trata o teto zero sem dividir por ele', async () => {
    await withSpend(0, 0);

    expect(spendText()).toContain('US$ 0,00 de US$ 0,00 (0%)');
    expect(spendText()).not.toContain(WARNING);
  });

  it('diz que o gasto não pôde ser lido quando ele não vem', async () => {
    await loaded(await enabledApi());

    expect(spendText()).toContain(
      'O teto e o gasto do mês não puderam ser lidos agora.',
    );
    expect(screen.queryByRole('progressbar')).toBeNull();
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('inscreve a alteração não gravada na guarda de saída', async () => {
    await loaded();
    const leaving = () => {
      const event = new Event('beforeunload', { cancelable: true });
      window.dispatchEvent(event);
      return event.defaultPrevented;
    };
    expect(leaving()).toBe(false);

    fireEvent.click(screen.getByRole('checkbox', { name: SWITCH }));

    expect(leaving()).toBe(true);
  });
});
