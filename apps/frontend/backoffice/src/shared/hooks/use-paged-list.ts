import { useCallback, useEffect, useRef, useState } from 'react';

import type { ApiError, ApiResult } from '@/shared/api/api-result';
import type { Page } from '@/shared/api/board-contract';

import { useReloadOnFocus } from './use-reload-on-focus';

/** Onde está a primeira página: lendo, pronta ou com falha, com o motivo para a tela. */
export type PagedPhase =
  | { readonly kind: 'loading' }
  | { readonly kind: 'ready' }
  | { readonly kind: 'failed'; readonly message: string };

/** Os itens lidos até aqui, página a página, e as saídas de cada falha. */
export interface PagedList<T> {
  readonly phase: PagedPhase;
  readonly items: readonly T[];
  readonly hasMore: boolean;
  readonly loadingMore: boolean;
  /** Por que a página seguinte não veio; o que já foi lido continua na tela. */
  readonly moreFailure?: string;
  readonly loadMore: () => void;
  /** Lê de novo do começo, sem tirar da tela o que ela mostra até a resposta chegar. */
  readonly reload: () => void;
  /** Lê de novo do começo, depois de uma falha. */
  readonly retry: () => void;
}

export interface UsePagedListParams<T> {
  /**
   * Lê a página do cursor dado, ou a primeira sem ele. Uma função nova recomeça a leitura: monte-a com `useCallback`
   * sobre o que define a lista (workspace, filtro).
   */
  readonly readPage: (cursor?: string) => Promise<ApiResult<Page<T>>>;
  /** O texto de tela de uma falha. */
  readonly messageOf: (error: ApiError) => string;
}

interface PagedState<T> {
  readonly phase: PagedPhase;
  readonly items: readonly T[];
  readonly nextCursor: string | null;
  readonly loadingMore: boolean;
  readonly moreFailure?: string;
}

function initialState<T>(): PagedState<T> {
  return {
    phase: { kind: 'loading' },
    items: [],
    nextCursor: null,
    loadingMore: false,
  };
}

/**
 * Uma lista paginada da API: a primeira página ao montar e a cada `readPage` novo, a seguinte quando a pessoa pede, e
 * a releitura quando ela volta para a aba ou quando a tela pede. A resposta de um pedido que ficou para trás é
 * descartada.
 *
 * NOTE: a releitura silenciosa que falha deixa na tela o que já estava; só a primeira leitura mostra a falha.
 */
export function usePagedList<T>(params: UsePagedListParams<T>): PagedList<T> {
  const { readPage, messageOf } = params;
  const [state, setState] = useState<PagedState<T>>(initialState);
  const latestRequest = useRef(0);

  const readFirst = useCallback(
    async (silent: boolean) => {
      latestRequest.current += 1;
      const request = latestRequest.current;
      if (!silent) {
        setState(initialState());
      }
      const result = await readPage();
      if (request !== latestRequest.current) {
        return;
      }
      if (result.ok) {
        setState({
          phase: { kind: 'ready' },
          items: result.value.items,
          nextCursor: result.value.nextCursor,
          loadingMore: false,
        });
      } else if (!silent) {
        const message = messageOf(result.error);
        setState({ ...initialState(), phase: { kind: 'failed', message } });
      }
    },
    [readPage, messageOf],
  );

  useEffect(() => {
    void readFirst(false);
  }, [readFirst]);

  useReloadOnFocus({
    reload: () => void readFirst(true),
    enabled: state.phase.kind === 'ready',
  });

  function loadMore() {
    const cursor = state.nextCursor;
    if (cursor === null || state.loadingMore) {
      return;
    }
    const request = latestRequest.current;
    setState((previous) => ({
      ...previous,
      loadingMore: true,
      moreFailure: undefined,
    }));
    void readPage(cursor).then((result) => {
      if (request !== latestRequest.current) {
        return;
      }
      setState((previous) =>
        result.ok
          ? {
              ...previous,
              items: [...previous.items, ...result.value.items],
              nextCursor: result.value.nextCursor,
              loadingMore: false,
            }
          : {
              ...previous,
              loadingMore: false,
              moreFailure: messageOf(result.error),
            },
      );
    });
  }

  return {
    phase: state.phase,
    items: state.items,
    hasMore: state.nextCursor !== null,
    loadingMore: state.loadingMore,
    moreFailure: state.moreFailure,
    loadMore,
    reload: () => void readFirst(true),
    retry: () => void readFirst(false),
  };
}
