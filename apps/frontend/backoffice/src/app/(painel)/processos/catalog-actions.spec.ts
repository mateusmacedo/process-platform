import { failed } from '@/shared/api/api-result';
import {
  type FakeProcessApi,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import type { ProcessSummary } from '@/shared/api/process-contract';
import { PROCESS_ERROR_MESSAGES } from '@/shared/api/process-errors';

import {
  type CatalogActionsWorkspace,
  createCatalogActions,
} from './catalog-actions';
import type { OpenedProcess } from './load-opened-process';

const WORKSPACE_ID = 'w-1';
const NEW_DOCUMENT = { version: 2, marca: 'novo' };

/** As ações que esperaram a confirmação da troca de processo, na ordem em que foram pedidas. */
const guardedRuns: (() => void)[] = [];

interface Harness {
  readonly api: FakeProcessApi;
  readonly workspace: CatalogActionsWorkspace;
  readonly openProcess: ReturnType<typeof vi.fn>;
  readonly showNotice: ReturnType<typeof vi.fn>;
  readonly remount: ReturnType<typeof vi.fn>;
  readonly refresh: ReturnType<typeof vi.fn>;
}

interface HarnessParams {
  readonly guarded?: boolean;
  readonly opened?: OpenedProcess;
  readonly withoutSource?: boolean;
  /** A revisão que a lista mostra do processo aberto; sem ela, a do serviço. */
  readonly listedRevision?: number;
}

/** As ações sobre o serviço simulado com "Primeiro" e "Segundo" em uso e "Antigo" arquivado, com o primeiro aberto. */
function harness(params: HarnessParams = {}): Harness {
  const api = fakeProcessApi([
    { name: 'Primeiro' },
    { name: 'Segundo' },
    { name: 'Antigo', archived: true },
  ]);
  const live = api.summaries().filter((item) => !item.archived);
  const archived = api.summaries().filter((item) => item.archived);
  const first = live[0] as ProcessSummary;
  const active: ProcessSummary = {
    ...first,
    revision: params.listedRevision ?? first.revision,
  };
  const openProcess = vi.fn();
  const showNotice = vi.fn();
  const remount = vi.fn();
  const refresh = vi.fn(async () => true);
  const workspace: CatalogActionsWorkspace = {
    active,
    live,
    archived,
    opened: params.opened ?? { kind: 'none' },
    catalog: {
      source: params.withoutSource ? null : { api, workspaceId: WORKSPACE_ID },
      refresh,
    },
    openProcess,
    requestGuarded: (run) => {
      if (params.guarded) {
        guardedRuns.push(run);
        return;
      }
      run();
    },
    showNotice,
    remount,
  };
  return { api, workspace, openProcess, showNotice, remount, refresh };
}

function actionsOf(setup: Harness) {
  return createCatalogActions({
    workspace: setup.workspace,
    newDocument: NEW_DOCUMENT,
  });
}

afterEach(() => {
  guardedRuns.length = 0;
});

describe('createCatalogActions: criar', () => {
  it('cria com o desenho novo, relê o catálogo e abre o processo criado', async () => {
    const setup = harness();

    const refusal = await actionsOf(setup).create('Terceiro');

    expect(refusal).toBeNull();
    const created = setup.api.summaries().at(-1);
    expect(created?.name).toBe('Terceiro');
    expect(setup.api.draftOf(created?.id ?? '')?.document).toEqual(
      NEW_DOCUMENT,
    );
    expect(setup.refresh).toHaveBeenCalledTimes(1);
    expect(setup.openProcess).toHaveBeenCalledWith(created?.id);
  });

  it('devolve a recusa do serviço para o diálogo, sem abrir nada', async () => {
    const setup = harness();

    const refusal = await actionsOf(setup).create('primeiro');

    expect(refusal).toBe('Já existe um processo com esse nome neste espaço.');
    expect(setup.openProcess).not.toHaveBeenCalled();
  });

  it('com alteração não salva espera a confirmação e, depois dela, mostra a recusa como aviso', async () => {
    const setup = harness({ guarded: true });

    const immediate = await actionsOf(setup).create('primeiro');

    expect(immediate).toBeNull();
    expect(setup.api.calls).toEqual([]);
    guardedRuns[0]?.();
    await vi.waitFor(() =>
      expect(setup.showNotice).toHaveBeenCalledWith(
        'Já existe um processo com esse nome neste espaço.',
      ),
    );
  });

  it('não faz nada sem espaço de trabalho ativo', async () => {
    const setup = harness({ withoutSource: true });

    expect(await actionsOf(setup).create('Terceiro')).toBeNull();
    expect(setup.api.calls).toEqual([]);
  });
});

describe('createCatalogActions: renomear e descrever', () => {
  it('renomeia com a revisão que a lista mostra, sem ler o processo, e relê o catálogo', async () => {
    const setup = harness();

    const renamed = await actionsOf(setup).rename('Principal');

    expect(renamed).toBeNull();
    expect(setup.api.summaries()[0]).toMatchObject({ name: 'Principal' });
    expect(setup.api.calls).toEqual(['changeProcess:p-1']);
    expect(setup.refresh).toHaveBeenCalledTimes(1);
  });

  it('descreve com a revisão que a lista mostra, sem ler o processo, e relê o catálogo', async () => {
    const setup = harness();

    const described = await actionsOf(setup).describe('Texto');

    expect(described).toBeNull();
    expect(setup.api.summaries()[0]).toMatchObject({ description: 'Texto' });
    expect(setup.api.calls).toEqual(['changeProcess:p-1']);
    expect(setup.refresh).toHaveBeenCalledTimes(1);
  });

  it('devolve a recusa do nome repetido', async () => {
    const setup = harness();

    expect(await actionsOf(setup).rename('segundo')).toBe(
      'Já existe um processo com esse nome neste espaço.',
    );
    expect(setup.refresh).not.toHaveBeenCalled();
  });

  it('devolve a recusa da revisão velha, sem mudar nada', async () => {
    const setup = harness({ listedRevision: 99 });

    expect(await actionsOf(setup).rename('Principal')).toBe(
      PROCESS_ERROR_MESSAGES.precondition_failed,
    );
    expect(setup.api.summaries()[0]?.name).toBe('Primeiro');
    expect(setup.refresh).not.toHaveBeenCalled();
  });

  it('não faz nada sem processo aberto', async () => {
    const setup = harness();
    const noActive = {
      ...setup.workspace,
      active: undefined,
    } satisfies CatalogActionsWorkspace;

    const actions = createCatalogActions({
      workspace: noActive,
      newDocument: NEW_DOCUMENT,
    });

    expect(await actions.rename('Principal')).toBeNull();
    expect(setup.api.calls).toEqual([]);
  });
});

describe('createCatalogActions: duplicar, arquivar e restaurar', () => {
  it('duplica o aberto, relê o catálogo e abre a cópia', async () => {
    const setup = harness();

    actionsOf(setup).duplicate();

    await vi.waitFor(() => expect(setup.openProcess).toHaveBeenCalled());
    const copy = setup.api.summaries().at(-1);
    expect(copy?.name).toBe('Primeiro (cópia 1)');
    expect(setup.openProcess).toHaveBeenCalledWith(copy?.id);
  });

  it('mostra como aviso a falha ao duplicar', async () => {
    const setup = harness();
    setup.api.failNext('duplicateProcess', failed({ kind: 'timeout' }));

    actionsOf(setup).duplicate();

    await vi.waitFor(() => expect(setup.showNotice).toHaveBeenCalled());
    expect(setup.openProcess).not.toHaveBeenCalled();
  });

  it('arquiva o aberto e abre o vizinho dele na lista', async () => {
    const setup = harness();

    actionsOf(setup).archive();

    await vi.waitFor(() =>
      expect(setup.openProcess).toHaveBeenCalledWith('p-2'),
    );
    expect(setup.api.summaries()[0]?.archived).toBe(true);
  });

  it('mostra como aviso a recusa ao arquivar e não troca de processo', async () => {
    const setup = harness();
    setup.api.failNext('archiveProcess', failed({ kind: 'timeout' }));

    actionsOf(setup).archive();

    await vi.waitFor(() => expect(setup.showNotice).toHaveBeenCalled());
    expect(setup.openProcess).not.toHaveBeenCalled();
  });

  it('restaura um arquivado', async () => {
    const setup = harness();

    actionsOf(setup).restore('p-3');

    await vi.waitFor(() => expect(setup.refresh).toHaveBeenCalled());
    expect(setup.api.summaries()[2]?.archived).toBe(false);
  });
});

describe('createCatalogActions: abrir uma versão como rascunho', () => {
  async function opened(setup: Harness): Promise<OpenedProcess> {
    const { loadOpenedProcess } = await import('./load-opened-process');
    return loadOpenedProcess({
      api: setup.api,
      workspaceId: WORKSPACE_ID,
      process: setup.workspace.active as ProcessSummary,
      others: [],
      onConflict: vi.fn(),
      onSaved: vi.fn(),
    });
  }

  function withVersion(): Harness {
    const api = fakeProcessApi([
      {
        name: 'Primeiro',
        document: { version: 2, marca: 'rascunho' },
        versions: [{ document: { version: 2, marca: 'versão 1' } }],
      },
    ]);
    const base = harness();
    const live = api.summaries();
    return {
      ...base,
      api,
      workspace: {
        ...base.workspace,
        active: live[0] as ProcessSummary,
        live,
        catalog: {
          ...base.workspace.catalog,
          source: { api, workspaceId: WORKSPACE_ID },
        },
      },
    };
  }

  it('grava o desenho da versão como rascunho e remonta o editor', async () => {
    const seeded = withVersion();
    const ready = await opened(seeded);
    const setup: Harness = {
      ...seeded,
      workspace: { ...seeded.workspace, opened: ready },
    };

    actionsOf(setup).openVersion(1);

    await vi.waitFor(() => expect(setup.remount).toHaveBeenCalled());
    expect(setup.api.draftOf('p-1')?.document).toEqual({
      version: 2,
      marca: 'versão 1',
    });
  });

  it('mostra como aviso a falha ao ler a versão e não remonta', async () => {
    const seeded = withVersion();
    const ready = await opened(seeded);
    const setup: Harness = {
      ...seeded,
      workspace: { ...seeded.workspace, opened: ready },
    };
    setup.api.failNext('readVersion', failed({ kind: 'network' }));

    actionsOf(setup).openVersion(1);

    await vi.waitFor(() => expect(setup.showNotice).toHaveBeenCalled());
    expect(setup.remount).not.toHaveBeenCalled();
  });

  it('mostra como aviso a falha ao gravar o rascunho e não remonta', async () => {
    const seeded = withVersion();
    const ready = await opened(seeded);
    const setup: Harness = {
      ...seeded,
      workspace: { ...seeded.workspace, opened: ready },
    };
    setup.api.failNext('saveDraft', failed({ kind: 'timeout' }));

    actionsOf(setup).openVersion(1);

    await vi.waitFor(() => expect(setup.showNotice).toHaveBeenCalled());
    expect(setup.remount).not.toHaveBeenCalled();
  });

  it('não faz nada enquanto o editor não abriu', async () => {
    const setup = withVersion();

    actionsOf(setup).openVersion(1);

    expect(setup.api.calls).toEqual([]);
  });
});
