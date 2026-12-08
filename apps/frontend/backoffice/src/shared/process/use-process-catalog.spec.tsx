import { act, render, renderHook, waitFor } from '@testing-library/react';
import { useEffect } from 'react';

import { EMPTY_CATALOG } from './catalog';
import { renameDefinition } from './catalog-changes';
import {
  type ProcessCatalogAccess,
  useProcessCatalog,
} from './use-process-catalog';
import {
  AT,
  creating,
  names,
  refuseWrites,
  renderLoaded,
  storeCatalog,
  stored,
  storedNames,
} from './use-process-catalog-test-kit';

interface EarlyChangeProps {
  readonly update: ProcessCatalogAccess['update'];
}

/** Filho que muda o catálogo no próprio efeito, antes de o efeito de leitura da tela rodar. */
function EarlyChange({ update }: EarlyChangeProps) {
  useEffect(() => {
    update(creating('Cobrança'));
  }, [update]);
  return null;
}

function EagerScreen() {
  const { update } = useProcessCatalog();
  return <EarlyChange update={update} />;
}

describe('useProcessCatalog: leitura, mudança e falha de gravação', () => {
  beforeEach(() => localStorage.clear());

  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  describe('leitura', () => {
    it('começa vazio e sem leitura, como na renderização do servidor', async () => {
      storeCatalog(stored);
      const renders: ProcessCatalogAccess[] = [];

      renderHook(() => {
        const access = useProcessCatalog();
        renders.push(access);
        return access;
      });

      expect(renders[0]).toMatchObject({
        catalog: EMPTY_CATALOG,
        loaded: false,
        storageFailed: false,
      });
      await waitFor(() => expect(renders.at(-1)?.loaded).toBe(true));
    });

    it('lê o catálogo gravado depois de montar', async () => {
      storeCatalog(stored);

      const { result } = await renderLoaded();

      expect(result.current.catalog).toEqual(stored);
    });

    it('sem catálogo gravado, termina a leitura com o catálogo vazio', async () => {
      const { result } = await renderLoaded();

      expect(result.current.catalog).toBe(EMPTY_CATALOG);
    });

    it('com o armazenamento bloqueado, termina a leitura com o catálogo vazio', async () => {
      vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
        throw new DOMException('bloqueado', 'SecurityError');
      });

      const { result } = await renderLoaded();

      expect(result.current.catalog).toBe(EMPTY_CATALOG);
    });
  });

  describe('mudança', () => {
    it('aplica a mudança, devolve o resultado dela e grava', async () => {
      storeCatalog(stored);
      const { result } = await renderLoaded();

      const created = await act(async () =>
        result.current.update(creating('Cobrança')),
      );

      expect(created).toMatchObject({ ok: true, definitionId: 'process-2' });
      expect(names(result.current)).toEqual(['Atendimento', 'Cobrança']);
      expect(storedNames()).toEqual(['Atendimento', 'Cobrança']);
      expect(result.current.storageFailed).toBe(false);
    });

    it('cria o primeiro processo quando não há catálogo gravado', async () => {
      const { result } = await renderLoaded();

      await act(async () => result.current.update(creating('Cobrança')));

      expect(storedNames()).toEqual(['Cobrança']);
    });

    it('devolve a recusa sem mudar nem gravar', async () => {
      storeCatalog(stored);
      const { result } = await renderLoaded();
      const setItem = vi.spyOn(Storage.prototype, 'setItem');

      const refused = await act(async () =>
        result.current.update(creating('atendimento')),
      );

      expect(refused).toMatchObject({
        ok: false,
        refusal: { code: 'name-taken' },
      });
      expect(names(result.current)).toEqual(['Atendimento']);
      expect(setItem).not.toHaveBeenCalled();
    });

    it('não grava a mudança que deixa o catálogo como estava', async () => {
      storeCatalog(stored);
      const { result } = await renderLoaded();
      const setItem = vi.spyOn(Storage.prototype, 'setItem');

      await act(async () =>
        result.current.update((catalog) =>
          renameDefinition({
            catalog,
            definitionId: 'process-1',
            name: 'Atendimento',
            at: AT,
          }),
        ),
      );

      expect(setItem).not.toHaveBeenCalled();
    });

    it('aplica a segunda mudança sobre o resultado da primeira', async () => {
      storeCatalog(stored);
      const { result } = await renderLoaded();

      await act(async () => {
        result.current.update(creating('Cobrança'));
        result.current.update(creating('Compras'));
      });

      expect(storedNames()).toEqual(['Atendimento', 'Cobrança', 'Compras']);
    });

    it('parte do catálogo gravado quando a mudança vem antes da primeira leitura', async () => {
      storeCatalog(stored);

      render(<EagerScreen />);

      await waitFor(() =>
        expect(storedNames()).toEqual(['Atendimento', 'Cobrança']),
      );
    });
  });

  describe('falha de gravação', () => {
    it('vira estado e mantém a mudança na memória', async () => {
      storeCatalog(stored);
      const { result } = await renderLoaded();
      refuseWrites();

      await act(async () => result.current.update(creating('Cobrança')));

      expect(result.current.storageFailed).toBe(true);
      expect(names(result.current)).toEqual(['Atendimento', 'Cobrança']);
      expect(storedNames()).toEqual(['Atendimento']);
    });

    it('some quando a gravação seguinte dá certo', async () => {
      storeCatalog(stored);
      const { result } = await renderLoaded();
      vi.spyOn(Storage.prototype, 'setItem').mockImplementationOnce(() => {
        throw new DOMException('cheio', 'QuotaExceededError');
      });
      await act(async () => result.current.update(creating('Cobrança')));

      await act(async () => result.current.update(creating('Compras')));

      expect(result.current.storageFailed).toBe(false);
      expect(storedNames()).toEqual(['Atendimento', 'Cobrança', 'Compras']);
    });
  });
});
