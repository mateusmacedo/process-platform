import { useEffect, useRef, useState } from 'react';

import type { Reading, ReadPage } from './store/board-store';

/** Onde está a primeira leitura: lendo, pronta ou com falha, com o motivo em uma frase para a tela. */
export type ReadPhase =
  | { readonly kind: 'loading' }
  | { readonly kind: 'ready' }
  | { readonly kind: 'failed'; readonly message: string };

/** O que a tela lê aos poucos, uma página por vez, e as saídas de cada falha. */
export interface PagedReading<T> {
  readonly items: readonly T[];
  readonly phase: ReadPhase;
  readonly hasMore: boolean;
  /** A página seguinte está a caminho. */
  readonly loadingMore: boolean;
  /** Por que a página seguinte não veio; o que já foi lido continua na tela. */
  readonly moreFailure?: string;
  readonly loadMore: () => void;
  /** Lê de novo do começo, depois de uma falha. */
  readonly retry: () => void;
}

/** Lê uma página; sem cursor, a primeira. */
export type PageReader<T> = (cursor?: string) => Promise<Reading<ReadPage<T>>>;

export interface UseReadPagesParams<T> {
  /** Sempre a mesma função para a mesma leitura; `null` não lê nada (fora do quadro do serviço). */
  readonly read: PageReader<T> | null;
  /** De quem é a leitura, como o card aberto: trocar volta ao carregamento. */
  readonly subject: string;
  /** Muda quando a leitura ficou velha: relê do começo sem tirar da tela o que já foi lido. */
  readonly version: number;
}

interface PagesState<T> {
  readonly subject: string;
  readonly items: readonly T[];
  /** Quantas páginas estão em `items`; a releitura pede de novo a mesma quantidade. */
  readonly pages: number;
  readonly nextCursor: string | null;
  readonly phase: ReadPhase;
  readonly loadingMore: boolean;
  readonly moreFailure?: string;
}

const LOADING: ReadPhase = { kind: 'loading' };
const READY: ReadPhase = { kind: 'ready' };

function unread<T>(subject: string): PagesState<T> {
  return {
    subject,
    items: [],
    pages: 0,
    nextCursor: null,
    phase: LOADING,
    loadingMore: false,
  };
}

interface FirstPageParams<T> {
  readonly previous: PagesState<T>;
  readonly subject: string;
  readonly result: Reading<ReadPages<T>>;
}

/** As páginas lidas de uma vez, e quantas são. */
interface ReadPages<T> extends ReadPage<T> {
  readonly pages: number;
}

/** Lê a primeira página e as seguintes até somar `pages`, ou até a leitura acabar; a falha de qualquer uma é a da leitura. */
async function readUpTo<T>(
  read: PageReader<T>,
  pages: number,
): Promise<Reading<ReadPages<T>>> {
  const items: T[] = [];
  let cursor: string | undefined;
  let nextCursor: string | null = null;
  let count = 0;
  while (count < Math.max(1, pages)) {
    const result = await read(cursor);
    if (!result.ok) {
      return result;
    }
    items.push(...result.value.items);
    nextCursor = result.value.nextCursor;
    count += 1;
    if (nextCursor === null) {
      break;
    }
    cursor = nextCursor;
  }
  return { ok: true, value: { items, nextCursor, pages: count } };
}

/** As páginas lidas no lugar do que havia; na falha, o que já estava na tela do mesmo assunto fica. */
function withFirstPage<T>(params: FirstPageParams<T>): PagesState<T> {
  const { previous, subject, result } = params;
  if (result.ok) {
    return {
      subject,
      items: result.value.items,
      pages: result.value.pages,
      nextCursor: result.value.nextCursor,
      phase: READY,
      loadingMore: false,
    };
  }
  const kept = previous.subject === subject ? previous : unread<T>(subject);
  return {
    ...kept,
    phase: { kind: 'failed', message: result.message },
    loadingMore: false,
  };
}

interface NextPageParams<T> {
  readonly previous: PagesState<T>;
  readonly result: Reading<ReadPage<T>>;
}

function withNextPage<T>(params: NextPageParams<T>): PagesState<T> {
  const { previous, result } = params;
  if (!result.ok) {
    return { ...previous, loadingMore: false, moreFailure: result.message };
  }
  return {
    ...previous,
    items: [...previous.items, ...result.value.items],
    pages: previous.pages + 1,
    nextCursor: result.value.nextCursor,
    loadingMore: false,
  };
}

/** A lista inteira como uma página só, para quem lê sem cursor. */
export function singlePage<T>(
  reading: Reading<readonly T[]>,
): Reading<ReadPage<T>> {
  if (!reading.ok) {
    return reading;
  }
  return { ok: true, value: { items: reading.value, nextCursor: null } };
}

/**
 * Lê aos poucos o que a tela pede à parte do quadro: a primeira página ao montar e, a cada nova versão, as mesmas
 * páginas que a tela já mostrava; a seguinte vem quando a pessoa pede. A resposta de um pedido que ficou para trás é descartada.
 */
export function useReadPages<T>(
  params: UseReadPagesParams<T>,
): PagedReading<T> {
  const { read, subject, version } = params;
  const [state, setState] = useState<PagesState<T>>(() => unread<T>(subject));
  const [attempt, setAttempt] = useState(0);
  const latestRequest = useRef(0);
  const shownPages = useRef(0);
  const current = state.subject === subject ? state : unread<T>(subject);

  useEffect(() => {
    shownPages.current = state.subject === subject ? state.pages : 0;
  }, [state, subject]);

  // biome-ignore lint/correctness/useExhaustiveDependencies: `version` e `attempt` só pedem a releitura
  useEffect(() => {
    if (read === null) {
      return;
    }
    latestRequest.current += 1;
    const request = latestRequest.current;
    void readUpTo(read, shownPages.current).then((result) => {
      if (request === latestRequest.current) {
        setState((previous) => withFirstPage({ previous, subject, result }));
      }
    });
  }, [read, subject, version, attempt]);

  function loadMore() {
    const cursor = current.nextCursor;
    if (read === null || cursor === null || current.loadingMore) {
      return;
    }
    const request = latestRequest.current;
    setState((previous) => ({
      ...previous,
      loadingMore: true,
      moreFailure: undefined,
    }));
    void read(cursor).then((result) => {
      if (request === latestRequest.current) {
        setState((previous) => withNextPage({ previous, result }));
      }
    });
  }

  return {
    items: current.items,
    phase: read === null ? READY : current.phase,
    hasMore: current.nextCursor !== null,
    loadingMore: current.loadingMore,
    moreFailure: current.moreFailure,
    loadMore,
    retry: () => setAttempt((count) => count + 1),
  };
}
