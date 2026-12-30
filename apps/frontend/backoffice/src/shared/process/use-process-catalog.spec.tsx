import { render, waitFor } from '@testing-library/react';

import { failed, succeeded } from '@/shared/api/api-result';
import type { ProcessApi } from '@/shared/api/process-api';
import { fakeProcessApi } from '@/shared/api/process-api-fake';

import { ProcessProviders } from './process-providers-test-kit';
import {
  type CatalogScope,
  type ProcessCatalogAccess,
  useProcessCatalog,
} from './use-process-catalog';

interface ProbeProps {
  readonly scope?: CatalogScope;
  readonly onRead: (access: ProcessCatalogAccess) => void;
}

function Probe({ scope, onRead }: Readonly<ProbeProps>) {
  onRead(useProcessCatalog({ scope }));
  return null;
}

interface RenderedCatalog {
  /** O catálogo como a tela o vê agora. */
  readonly current: () => ProcessCatalogAccess;
}

interface RenderCatalogParams {
  readonly processes: ProcessApi;
  readonly workspaceId?: string | null;
  readonly scope?: CatalogScope;
}

function renderCatalog(params: RenderCatalogParams): RenderedCatalog {
  let seen: ProcessCatalogAccess | undefined;
  render(
    <ProcessProviders
      processes={params.processes}
      workspaceId={params.workspaceId}
    >
      <Probe
        scope={params.scope}
        onRead={(access) => {
          seen = access;
        }}
      />
    </ProcessProviders>,
  );
  return {
    current: () => {
      if (seen === undefined) {
        throw new Error('O catálogo ainda não foi lido pela tela.');
      }
      return seen;
    },
  };
}

function summary(id: string, name: string) {
  return {
    id,
    name,
    description: null,
    archived: false,
    draftRevision: { id: 'r-1', number: 1 },
    lastVersion: null,
    updatedAt: '2026-12-01T10:00:00.000Z',
    revision: 1,
  };
}

describe('useProcessCatalog', () => {
  it('lê só os processos em uso por padrão, depois de montar', async () => {
    const api = fakeProcessApi([
      { name: 'Compras' },
      { name: 'Antigo', archived: true },
    ]);

    const catalog = renderCatalog({ processes: api });

    expect(catalog.current().loaded).toBe(false);
    await waitFor(() => expect(catalog.current().loaded).toBe(true));
    expect(catalog.current().processes.map((item) => item.name)).toEqual([
      'Compras',
    ]);
    expect(catalog.current().archived).toEqual([]);
    expect(catalog.current().source?.workspaceId).toBe('w-1');
  });

  it('lê também os arquivados com o escopo `all`', async () => {
    const api = fakeProcessApi([
      { name: 'Compras' },
      { name: 'Antigo', archived: true },
    ]);

    const catalog = renderCatalog({ processes: api, scope: 'all' });

    await waitFor(() => expect(catalog.current().loaded).toBe(true));
    expect(catalog.current().archived.map((item) => item.name)).toEqual([
      'Antigo',
    ]);
  });

  it('junta as páginas da lista até o cursor acabar', async () => {
    const pages = [
      { items: [summary('p-1', 'A')], nextCursor: 'c-2' },
      { items: [summary('p-2', 'B')], nextCursor: null },
    ];
    const api = {
      ...fakeProcessApi(),
      listProcesses: vi.fn(async () => succeeded(pages.shift() ?? pages[0])),
    } as unknown as ProcessApi;

    const catalog = renderCatalog({ processes: api });

    await waitFor(() => expect(catalog.current().loaded).toBe(true));
    expect(catalog.current().processes.map((item) => item.id)).toEqual([
      'p-1',
      'p-2',
    ]);
  });

  it('mostra a falha da leitura com a mensagem do code e lê de novo ao tentar outra vez', async () => {
    const api = fakeProcessApi([{ name: 'Compras' }]);
    api.failNext(
      'listProcesses',
      failed({
        kind: 'server',
        status: 502,
        problem: { type: 'process_unavailable', title: 'x', status: 502 },
      }),
    );

    const catalog = renderCatalog({ processes: api });

    await waitFor(() => expect(catalog.current().loadFailure).not.toBeNull());
    expect(catalog.current().loadFailure?.message).toContain(
      'O serviço de processos não respondeu a tempo',
    );
    expect(catalog.current().loaded).toBe(false);
    expect(catalog.current().loading).toBe(false);

    await catalog.current().reload();
    await waitFor(() => expect(catalog.current().loaded).toBe(true));
    expect(catalog.current().loadFailure).toBeNull();
  });

  it('relê em silêncio depois de uma mudança, sem mostrar a falha dela', async () => {
    const api = fakeProcessApi([{ name: 'Compras' }]);
    const catalog = renderCatalog({ processes: api });
    await waitFor(() => expect(catalog.current().loaded).toBe(true));
    await api.createProcess({
      idempotencyKey: 'k-1',
      workspaceId: 'w-1',
      name: 'Vendas',
      document: {},
    });

    expect(await catalog.current().refresh()).toBe(true);
    await waitFor(() => expect(catalog.current().processes).toHaveLength(2));

    api.failNext('listProcesses', failed({ kind: 'network' }));
    expect(await catalog.current().refresh()).toBe(false);
    expect(catalog.current().loadFailure).toBeNull();
    expect(catalog.current().processes).toHaveLength(2);
  });

  it('sem workspace ativo, diz que falta escolher um', () => {
    const api = fakeProcessApi([{ name: 'Compras' }]);

    const catalog = renderCatalog({ processes: api, workspaceId: null });

    expect(catalog.current().unavailable).toBe('no-workspace');
    expect(api.calls).toEqual([]);
  });
});
