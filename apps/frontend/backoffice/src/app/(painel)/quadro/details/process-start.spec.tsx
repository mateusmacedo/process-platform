import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import type { ProcessApi } from '@/shared/api/process-api';
import {
  type FakeProcessApi,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import { PlanOfDocumentProvider } from '@/shared/process/plan-of-document-context';
import { ProcessProviders } from '@/shared/process/process-providers-test-kit';

import { planOfDocument } from '../../processos/version-plan';
import type { BoardProcess } from '../model/board';
import { published } from '../process-test-kit';
import { ProcessStart } from './process-start';

type Start = (process: BoardProcess) => Promise<string | undefined>;

/** O serviço com os processos "Atendimento" e "Compra", este com duas versões publicadas. */
function service(): FakeProcessApi {
  return fakeProcessApi([
    published({ id: 'p1', name: 'Atendimento' }),
    published({ id: 'p2', name: 'Compra', versions: 2 }),
  ]);
}

interface RenderStartParams {
  readonly api: ProcessApi;
  readonly start?: Start;
}

function renderStart(params: RenderStartParams) {
  const start = vi.fn<Start>(
    params.start ?? (() => Promise.resolve(undefined)),
  );
  render(
    <ProcessProviders processes={params.api}>
      <PlanOfDocumentProvider value={planOfDocument}>
        <ProcessStart actions={{ start }} openLabel="Escolher processo" />
      </PlanOfDocumentProvider>
    </ProcessProviders>,
  );
  return start;
}

function opener(): HTMLElement {
  return screen.getByRole('button', { name: 'Escolher processo' });
}

function listCalls(api: FakeProcessApi): number {
  return api.calls.filter((call) => call === 'listProcesses').length;
}

/** Espera a leitura do catálogo terminar: a espera "Carregando os processos…" sai da tela. */
async function catalogRead(): Promise<void> {
  await waitFor(() => expect(screen.queryByRole('status')).toBeNull());
}

/** Abre a escolha do processo e espera a leitura do catálogo. */
async function openPicker(): Promise<void> {
  fireEvent.click(opener());
  await catalogRead();
}

describe('ProcessStart', () => {
  it('só lê o catálogo quando a pessoa abre a escolha', async () => {
    const api = service();
    renderStart({ api });
    expect(listCalls(api)).toBe(0);
    expect(opener().getAttribute('aria-expanded')).toBe('false');

    await openPicker();

    expect(listCalls(api)).toBe(1);
    expect(opener().getAttribute('aria-expanded')).toBe('true');
    expect(screen.getByRole('combobox', { name: 'Processo' })).toBeTruthy();
  });

  it('recolhe a escolha quando a pessoa aciona o botão de novo', async () => {
    renderStart({ api: service() });
    await openPicker();

    fireEvent.click(opener());

    await waitFor(() =>
      expect(opener().getAttribute('aria-expanded')).toBe('false'),
    );
    expect(screen.queryByRole('combobox', { name: 'Processo' })).toBeNull();
  });

  it('mostra a espera enquanto o catálogo é lido', async () => {
    const inner = service();
    let release = () => {};
    const gate = new Promise<void>((resolve) => {
      release = resolve;
    });
    const api: ProcessApi = {
      ...inner,
      listProcesses: async (listing) => {
        await gate;
        return inner.listProcesses(listing);
      },
    };
    renderStart({ api });

    fireEvent.click(opener());

    expect((await screen.findByRole('status')).textContent).toBe(
      'Carregando os processos…',
    );
    release();
    await catalogRead();
  });

  it('mostra o motivo quando a leitura falha e lê de novo quando a pessoa pede', async () => {
    const api = service();
    api.failNext(
      'listProcesses',
      failed({
        kind: 'server',
        status: 502,
        problem: { type: 'process_unavailable', title: 'x', status: 502 },
      }),
    );
    renderStart({ api });
    await openPicker();
    expect(screen.getByRole('alert').textContent).toContain(
      'Não foi possível carregar os processos. O serviço de processos não respondeu a tempo.',
    );
    expect(screen.queryByRole('combobox', { name: 'Processo' })).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(
      await screen.findByRole('combobox', { name: 'Processo' }),
    ).toBeTruthy();
    expect(listCalls(api)).toBe(2);
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('na nova tentativa, leva o foco ao botão que abriu a escolha', async () => {
    const api = service();
    api.failNext('listProcesses', failed({ kind: 'network' }));
    renderStart({ api });
    await openPicker();
    const retry = screen.getByRole('button', { name: 'Tentar de novo' });
    retry.focus();

    fireEvent.click(retry);

    await waitFor(() => expect(document.activeElement).toBe(opener()));
    await screen.findByRole('combobox', { name: 'Processo' });
  });

  it('inicia o primeiro processo da lista quando a pessoa não escolhe outro, com o roteiro lido da versão', async () => {
    const api = service();
    const start = renderStart({ api });
    await openPicker();

    fireEvent.click(screen.getByRole('button', { name: 'Iniciar processo' }));

    await waitFor(() =>
      expect(start).toHaveBeenCalledWith({
        definitionId: 'p1',
        version: 1,
        name: 'Atendimento',
        plan: expect.objectContaining({ steps: expect.any(Array) }),
      }),
    );
    expect(api.calls).toContain('readVersion:p1@1');
  });

  it('inicia o processo escolhido, na última versão publicada', async () => {
    const api = service();
    const start = renderStart({ api });
    await openPicker();
    const select = screen.getByRole('combobox', { name: 'Processo' });
    expect(
      Array.from(select.querySelectorAll('option')).map(
        (option) => option.textContent,
      ),
    ).toEqual(['Atendimento (versão 1)', 'Compra (versão 2)']);

    fireEvent.change(select, { target: { value: 'p2' } });
    fireEvent.click(screen.getByRole('button', { name: 'Iniciar processo' }));

    await waitFor(() =>
      expect(start).toHaveBeenCalledWith(
        expect.objectContaining({ definitionId: 'p2', version: 2 }),
      ),
    );
    expect(api.calls).toContain('readVersion:p2@2');
  });

  it('mostra junto do botão o motivo quando o quadro recusa iniciar o processo', async () => {
    renderStart({
      api: service(),
      start: () =>
        Promise.resolve('Este card já segue um processo em andamento.'),
    });
    await openPicker();

    fireEvent.click(screen.getByRole('button', { name: 'Iniciar processo' }));

    expect((await screen.findByRole('alert')).textContent).toBe(
      'Este card já segue um processo em andamento.',
    );
  });

  it('não inicia e diz o motivo quando a versão não pode ser lida', async () => {
    const api = service();
    const start = renderStart({ api });
    await openPicker();
    api.failNext('readVersion', failed({ kind: 'network' }));

    fireEvent.click(screen.getByRole('button', { name: 'Iniciar processo' }));

    expect((await screen.findByRole('alert')).textContent).toContain(
      'Não foi possível falar com o servidor.',
    );
    expect(start).not.toHaveBeenCalled();
  });

  it('oferece a última versão ativa: a versão desativada não inicia', async () => {
    const api = service();
    await api.deactivateVersion({
      workspaceId: 'w-1',
      processId: 'p2',
      version: 2,
    });
    const start = renderStart({ api });
    await openPicker();

    const select = screen.getByRole('combobox', { name: 'Processo' });
    expect(
      Array.from(select.querySelectorAll('option')).map(
        (option) => option.textContent,
      ),
    ).toEqual(['Atendimento (versão 1)', 'Compra (versão 1)']);
    fireEvent.change(select, { target: { value: 'p2' } });
    fireEvent.click(screen.getByRole('button', { name: 'Iniciar processo' }));

    await waitFor(() =>
      expect(start).toHaveBeenCalledWith(
        expect.objectContaining({ definitionId: 'p2', version: 1 }),
      ),
    );
    expect(api.calls).toContain('readVersion:p2@1');
    expect(api.calls).not.toContain('readVersion:p2@2');
  });

  it('não oferece o processo que não tem versão ativa', async () => {
    const api = service();
    await api.deactivateVersion({
      workspaceId: 'w-1',
      processId: 'p1',
      version: 1,
    });
    renderStart({ api });
    await openPicker();

    const select = screen.getByRole('combobox', { name: 'Processo' });
    expect(
      Array.from(select.querySelectorAll('option')).map(
        (option) => option.textContent,
      ),
    ).toEqual(['Compra (versão 2)']);
  });

  it('explica que não há processo a iniciar quando todas as versões estão desativadas', async () => {
    const api = fakeProcessApi([published({ id: 'p1', name: 'Atendimento' })]);
    await api.deactivateVersion({
      workspaceId: 'w-1',
      processId: 'p1',
      version: 1,
    });
    renderStart({ api });
    await openPicker();

    expect(screen.getByText(/Nenhum processo publicado ainda\./)).toBeTruthy();
    expect(screen.queryByRole('combobox', { name: 'Processo' })).toBeNull();
  });

  it('mostra o motivo quando a leitura das versões falha e lê de novo quando a pessoa pede', async () => {
    const api = service();
    api.failNext('listVersions', failed({ kind: 'network' }));
    renderStart({ api });
    await openPicker();

    expect(screen.getByRole('alert').textContent).toContain(
      'Não foi possível ler as versões dos processos. Não foi possível falar com o servidor.',
    );
    expect(screen.queryByRole('combobox', { name: 'Processo' })).toBeNull();
    const retry = screen.getByRole('button', { name: 'Tentar de novo' });
    retry.focus();
    fireEvent.click(retry);

    expect(
      await screen.findByRole('combobox', { name: 'Processo' }),
    ).toBeTruthy();
    expect(document.activeElement).toBe(opener());
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('explica o catálogo sem processo publicado e aponta o editor de processos', async () => {
    renderStart({
      api: fakeProcessApi([{ name: 'Rascunho', id: 'p1' }]),
    });
    await openPicker();

    expect(screen.getByText(/Nenhum processo publicado ainda\./)).toBeTruthy();
    const editor = screen.getByRole('link', {
      name: 'Abrir o editor de processos',
    });
    expect(editor.getAttribute('href')).toBe('/processos');
  });
});
