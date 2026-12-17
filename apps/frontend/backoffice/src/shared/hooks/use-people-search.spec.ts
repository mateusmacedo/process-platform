import { act, renderHook, waitFor } from '@testing-library/react';

import type { AccessApi } from '@/shared/api/access-api';
import type { Person } from '@/shared/api/access-contract';
import { type ApiResult, failed, succeeded } from '@/shared/api/api-result';

import {
  CREATED_TITLE,
  SEARCH_TITLE,
  usePeopleSearch,
} from './use-people-search';

const ANA: Person = {
  id: 'p-ana',
  name: 'Ana',
  email: 'ana@example.com',
  active: true,
};
const BIA: Person = {
  id: 'p-bia',
  name: 'Bia Lima',
  email: 'bia@example.com',
  active: false,
};

type Page = { items: readonly Person[]; nextCursor: string | null };

function apiReturning(...replies: ApiResult<Page>[]) {
  const searchPeople = vi.fn();
  for (const reply of replies) {
    searchPeople.mockResolvedValueOnce(reply);
  }
  return { api: { searchPeople } as unknown as AccessApi, searchPeople };
}

describe('usePeopleSearch', () => {
  it('começa sem resultado, sem falha e sem busca em andamento', () => {
    const { api } = apiReturning();

    const { result } = renderHook(() => usePeopleSearch(api));

    expect(result.current.found).toBeNull();
    expect(result.current.busy).toBe(false);
    expect(result.current.failure).toBeNull();
  });

  it('busca a primeira página e guarda o resultado com o cursor da próxima', async () => {
    const { api, searchPeople } = apiReturning(
      succeeded({ items: [ANA], nextCursor: 'c-2' }),
    );
    const { result } = renderHook(() => usePeopleSearch(api));

    act(() => result.current.search('ana'));

    await waitFor(() => expect(result.current.found).not.toBeNull());
    expect(searchPeople).toHaveBeenCalledWith({
      query: 'ana',
      cursor: undefined,
    });
    expect(result.current.found).toEqual({
      title: SEARCH_TITLE,
      query: 'ana',
      people: [ANA],
      cursor: 'c-2',
    });
    expect(result.current.busy).toBe(false);
  });

  it('fica ocupado até a busca voltar', async () => {
    let release: (reply: ApiResult<Page>) => void = () => undefined;
    const searchPeople = vi.fn(
      () =>
        new Promise<ApiResult<Page>>((resolve) => {
          release = resolve;
        }),
    );
    const { result } = renderHook(() =>
      usePeopleSearch({ searchPeople } as unknown as AccessApi),
    );

    act(() => result.current.search('ana'));

    await waitFor(() => expect(result.current.busy).toBe(true));
    release(succeeded({ items: [], nextCursor: null }));
    await waitFor(() => expect(result.current.busy).toBe(false));
  });

  it('carrega mais: pede a página do cursor e junta as pessoas', async () => {
    const { api, searchPeople } = apiReturning(
      succeeded({ items: [ANA], nextCursor: 'c-2' }),
      succeeded({ items: [BIA], nextCursor: null }),
    );
    const { result } = renderHook(() => usePeopleSearch(api));
    act(() => result.current.search('a'));
    await waitFor(() => expect(result.current.found?.cursor).toBe('c-2'));

    act(() => result.current.more());

    await waitFor(() => expect(result.current.found?.cursor).toBeNull());
    expect(searchPeople).toHaveBeenLastCalledWith({
      query: 'a',
      cursor: 'c-2',
    });
    expect(result.current.found?.people).toEqual([ANA, BIA]);
  });

  it('não pede nada ao carregar mais sem uma busca feita', () => {
    const { api, searchPeople } = apiReturning();
    const { result } = renderHook(() => usePeopleSearch(api));

    act(() => result.current.more());

    expect(searchPeople).not.toHaveBeenCalled();
  });

  it('guarda a busca sem resultado como lista vazia e sem próxima página', async () => {
    const { api } = apiReturning(succeeded({ items: [], nextCursor: null }));
    const { result } = renderHook(() => usePeopleSearch(api));

    act(() => result.current.search('ninguém'));

    await waitFor(() => expect(result.current.found).not.toBeNull());
    expect(result.current.found?.people).toEqual([]);
    expect(result.current.found?.cursor).toBeNull();
  });

  it('avisa a falha e mantém o resultado anterior; a busca seguinte limpa o aviso', async () => {
    const { api } = apiReturning(
      succeeded({ items: [ANA], nextCursor: null }),
      failed({
        kind: 'invalid',
        message: 'Padrão.',
        status: 403,
        problem: { type: 'forbidden', title: 'Falha ao buscar.', status: 403 },
      }),
      succeeded({ items: [BIA], nextCursor: null }),
    );
    const { result } = renderHook(() => usePeopleSearch(api));
    act(() => result.current.search('ana'));
    await waitFor(() => expect(result.current.found).not.toBeNull());

    act(() => result.current.search('bia'));
    await waitFor(() =>
      expect(result.current.failure).toBe('Falha ao buscar.'),
    );
    expect(result.current.found?.people).toEqual([ANA]);

    act(() => result.current.search('bia'));
    await waitFor(() => expect(result.current.failure).toBeNull());
    expect(result.current.found?.people).toEqual([BIA]);
  });

  it('mostra uma lista dada, como a da pessoa criada, e limpa o aviso', async () => {
    const { api } = apiReturning(
      failed({
        kind: 'invalid',
        message: 'Padrão.',
        status: 403,
        problem: { type: 'forbidden', title: 'Falha ao buscar.', status: 403 },
      }),
    );
    const { result } = renderHook(() => usePeopleSearch(api));
    act(() => result.current.search('ana'));
    await waitFor(() => expect(result.current.failure).not.toBeNull());

    act(() => result.current.show(CREATED_TITLE, [ANA]));

    expect(result.current.failure).toBeNull();
    expect(result.current.found).toEqual({
      title: CREATED_TITLE,
      query: '',
      people: [ANA],
      cursor: null,
    });
  });

  it('volta ao estado inicial ao limpar', async () => {
    const { api } = apiReturning(succeeded({ items: [ANA], nextCursor: null }));
    const { result } = renderHook(() => usePeopleSearch(api));
    act(() => result.current.search('ana'));
    await waitFor(() => expect(result.current.found).not.toBeNull());

    act(() => result.current.clear());

    expect(result.current.found).toBeNull();
    expect(result.current.failure).toBeNull();
  });
});
