import { act, renderHook, waitFor } from '@testing-library/react';

import { PanelApiProvider } from '@/shared/api/panel-api-context';

import { fakeDefinitionsApi } from './definitions-api-fake';
import { useProcessCatalog } from './use-process-catalog';
import {
  creating,
  fromOtherTab,
  names,
  storeCatalog,
  stored,
  storedNames,
} from './use-process-catalog-test-kit';

describe('useProcessCatalog: com a API do painel', () => {
  beforeEach(() => localStorage.clear());

  afterEach(() => {
    vi.restoreAllMocks();
    localStorage.clear();
  });

  describe('com a API do painel', () => {
    function withApi(api: ReturnType<typeof fakeDefinitionsApi>) {
      return renderHook(() => useProcessCatalog(), {
        wrapper: ({ children }) => (
          <PanelApiProvider
            value={{
              board: {} as never,
              cards: {} as never,
              processDefinitions: api,
            }}
          >
            {children}
          </PanelApiProvider>
        ),
      });
    }

    it('lê o catálogo do servidor, e não o do navegador', async () => {
      storeCatalog(fromOtherTab);
      const { result } = withApi(fakeDefinitionsApi(stored.definitions));

      await waitFor(() => expect(result.current.loaded).toBe(true));

      expect(names(result.current)).toEqual(['Atendimento']);
    });

    it('grava a mudança no servidor', async () => {
      const api = fakeDefinitionsApi(stored.definitions);
      const { result } = withApi(api);
      await waitFor(() => expect(result.current.loaded).toBe(true));

      await act(async () => result.current.update(creating('Cobrança')));

      await waitFor(() => expect(api.stored('process-2')).toBeDefined());
      expect(storedNames()).toEqual([]);
    });

    it('mostra o motivo quando o servidor não responde e lê na nova tentativa', async () => {
      const api = fakeDefinitionsApi(stored.definitions);
      api.failNext({ operation: 'list', kind: 'network' });
      const { result } = withApi(api);
      await waitFor(() => expect(result.current.loadFailure).not.toBeNull());

      await act(async () => {
        await result.current.reload();
      });

      expect(result.current).toMatchObject({ loaded: true, loadFailure: null });
      expect(names(result.current)).toEqual(['Atendimento']);
    });
  });
});
