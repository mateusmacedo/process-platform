import {
  act,
  fireEvent,
  render,
  renderHook,
  screen,
  waitFor,
} from '@testing-library/react';
import { Activity } from 'react';

import type { ProcessCatalog } from './catalog';
import { serializeCatalog } from './catalog-format';
import {
  scriptedCatalogStore,
  storeFailure,
} from './catalog-session-test-store';
import {
  CATALOG_STORAGE_KEY,
  type CatalogListener,
  type CatalogSaveResult,
  type CatalogStore,
} from './catalog-store';
import { useProcessCatalog } from './use-process-catalog';
import {
  creating,
  fromOtherTab,
  names,
  refuseWrites,
  renderLoaded,
  storeCatalog,
  stored,
  storedNames,
} from './use-process-catalog-test-kit';

/** Tela que lista os processos do catálogo e cria mais um. */
function Screen() {
  const { catalog, update } = useProcessCatalog();
  return (
    <>
      <button type="button" onClick={() => update(creating('Cobrança'))}>
        Criar processo
      </button>
      <ul aria-label="Processos">
        {catalog.definitions.map((definition) => (
          <li key={definition.id}>{definition.name}</li>
        ))}
      </ul>
    </>
  );
}

interface RouteProps {
  readonly visible: boolean;
}

/** Rota que o Next esconde ao navegar para outra, sem desmontar. */
function Route({ visible }: RouteProps) {
  return (
    <Activity mode={visible ? 'visible' : 'hidden'}>
      <Screen />
    </Activity>
  );
}

function listedNames(): (string | null)[] {
  return screen.getAllByRole('listitem').map((item) => item.textContent);
}

/** Armazenamento em memória, com a lista de quem está ouvindo. */
function fakeStore(initial: ProcessCatalog | null) {
  const listeners = new Set<CatalogListener>();
  const save = vi.fn(
    async (_catalog: ProcessCatalog): Promise<CatalogSaveResult> => ({
      ok: true,
    }),
  );
  const store: CatalogStore = {
    load: async () => ({ ok: true, catalog: initial }),
    save,
    overwrite: save,
    subscribe: (listener) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
  };
  return { store, save, listeners };
}

describe('useProcessCatalog: outras abas e armazenamento informado', () => {
  beforeEach(() => localStorage.clear());

  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  describe('outras abas e outras telas', () => {
    it('acompanha o que outra aba grava, sem gravar de volta', async () => {
      storeCatalog(stored);
      const { result } = await renderLoaded();
      const setItem = vi.spyOn(Storage.prototype, 'setItem');

      act(() => {
        window.dispatchEvent(
          new StorageEvent('storage', {
            key: CATALOG_STORAGE_KEY,
            newValue: serializeCatalog(fromOtherTab),
          }),
        );
      });

      expect(names(result.current)).toEqual(['Cobrança']);
      expect(setItem).not.toHaveBeenCalled();
    });

    it('faz a mudança seguinte sobre o que a outra aba gravou', async () => {
      storeCatalog(stored);
      const { result } = await renderLoaded();
      act(() => {
        window.dispatchEvent(
          new StorageEvent('storage', {
            key: CATALOG_STORAGE_KEY,
            newValue: serializeCatalog(fromOtherTab),
          }),
        );
      });

      await act(async () => result.current.update(creating('Compras')));

      expect(storedNames()).toEqual(['Cobrança', 'Compras']);
    });

    it('mostra numa tela o que outra tela da mesma aba grava', async () => {
      storeCatalog(stored);
      const editor = await renderLoaded();
      const board = await renderLoaded();

      await act(async () => editor.result.current.update(creating('Cobrança')));

      expect(names(board.result.current)).toEqual(['Atendimento', 'Cobrança']);
    });

    it('relê o catálogo quando a rota escondida volta a aparecer', async () => {
      storeCatalog(stored);
      const { rerender } = render(<Route visible />);
      await screen.findByText('Atendimento');
      rerender(<Route visible={false} />);
      storeCatalog(fromOtherTab);

      rerender(<Route visible />);

      await waitFor(() => expect(listedNames()).toEqual(['Cobrança']));
    });

    it('ao voltar a aparecer depois de uma gravação recusada, mantém o que está na memória', async () => {
      storeCatalog(stored);
      const { rerender } = render(<Route visible />);
      await screen.findByText('Atendimento');
      refuseWrites();
      await act(async () => {
        fireEvent.click(screen.getByRole('button', { name: 'Criar processo' }));
      });
      rerender(<Route visible={false} />);

      await act(async () => {
        rerender(<Route visible />);
      });

      expect(listedNames()).toEqual(['Atendimento', 'Cobrança']);
    });
  });

  describe('armazenamento informado', () => {
    it('lê e grava no armazenamento informado, não no do navegador', async () => {
      const { store, save } = fakeStore(stored);
      const { result } = await renderLoaded(store);

      const created = await act(async () =>
        result.current.update(creating('Cobrança')),
      );

      expect(result.current.loaded).toBe(true);
      expect(save).toHaveBeenCalledExactlyOnceWith(
        created.ok ? created.catalog : null,
      );
      expect(storedNames()).toEqual([]);
    });

    it('passa a mostrar o catálogo que o armazenamento avisa', async () => {
      const { store, listeners } = fakeStore(stored);
      const { result } = await renderLoaded(store);

      act(() => {
        for (const listener of listeners) {
          listener(fromOtherTab);
        }
      });

      expect(result.current.catalog).toBe(fromOtherTab);
    });

    it('para de ouvir o armazenamento ao desmontar', () => {
      const { store, listeners } = fakeStore(stored);
      const { unmount } = renderHook(() => useProcessCatalog(store));

      unmount();

      expect(listeners.size).toBe(0);
    });

    it('espera a gravação da mudança quando a tela pede', async () => {
      const { store, save } = fakeStore(stored);
      const { result } = await renderLoaded(store);

      const outcome = await act(async () =>
        result.current.commit(creating('Cobrança')),
      );

      expect(outcome).toMatchObject({ kind: 'saved' });
      expect(save).toHaveBeenCalledOnce();
      expect(names(result.current)).toEqual(['Atendimento', 'Cobrança']);
    });

    it('mostra o conflito e o encerra quando a tela escolhe manter a versão dela', async () => {
      const store = scriptedCatalogStore(stored);
      const { result, unmount } = await renderLoaded(store);
      store.nextSaves.push(
        storeFailure({ kind: 'conflict', message: 'alterado em outro lugar' }),
      );
      act(() => {
        result.current.update(creating('Cobrança'));
      });
      await waitFor(() => expect(result.current.conflict).not.toBeNull());

      await act(async () => {
        await result.current.keepMine();
      });
      unmount();

      expect(result.current.conflict).toBeNull();
      expect(store.overwrites).toHaveLength(1);
    });

    it('grava de novo quando a tela pede, depois de uma gravação que falhou', async () => {
      const store = scriptedCatalogStore(stored);
      const { result } = await renderLoaded(store);
      store.nextSaves.push(
        storeFailure({ kind: 'unavailable', message: 'sem rede' }),
      );
      act(() => {
        result.current.update(creating('Cobrança'));
      });
      await waitFor(() => expect(result.current.storageFailed).toBe(true));

      await act(async () => {
        await result.current.retrySave();
      });

      expect(result.current.storageFailed).toBe(false);
    });

    it('usa as opções da renderização mais recente na releitura automática', async () => {
      const { store } = fakeStore(stored);
      const first = vi.fn();
      const latest = vi.fn();
      const { result, rerender } = renderHook(
        (onRefreshed: () => void) =>
          useProcessCatalog(store, { onRefreshed, holdRefresh: () => false }),
        { initialProps: first },
      );
      await waitFor(() => expect(result.current.loaded).toBe(true));
      rerender(latest);

      await act(async () => {
        await result.current.refresh();
      });

      expect(first).not.toHaveBeenCalled();
      expect(latest).toHaveBeenCalledOnce();
    });
  });
});
