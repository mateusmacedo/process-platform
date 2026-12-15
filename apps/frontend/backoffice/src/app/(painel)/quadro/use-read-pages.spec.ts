import { act, renderHook, waitFor } from '@testing-library/react';

import type { Reading, ReadPage } from './store/board-store';
import {
  type PageReader,
  singlePage,
  type UseReadPagesParams,
  useReadPages,
} from './use-read-pages';

type Page = Reading<ReadPage<string>>;

interface PageParams {
  readonly items: readonly string[];
  readonly nextCursor: string | null;
}

function page({ items, nextCursor }: PageParams): Page {
  return { ok: true, value: { items, nextCursor } };
}

const FAILED: Page = { ok: false, message: 'Falhou.' };

/** Leitor que responde, em ordem, as páginas dadas. */
function readerOf(...answers: readonly Page[]) {
  const queue = [...answers];
  return vi.fn<PageReader<string>>(() =>
    Promise.resolve(queue.shift() ?? page({ items: [], nextCursor: null })),
  );
}

function renderPages(params: UseReadPagesParams<string>) {
  return renderHook(
    (props: UseReadPagesParams<string>) => useReadPages(props),
    {
      initialProps: params,
    },
  );
}

describe('useReadPages', () => {
  it('sem leitor, não lê nada e fica pronto e vazio', () => {
    const { result } = renderPages({ read: null, subject: 'x', version: 0 });

    expect(result.current.phase).toEqual({ kind: 'ready' });
    expect(result.current.items).toEqual([]);
    expect(result.current.hasMore).toBe(false);
  });

  it('lê a primeira página e junta a seguinte quando pedem', async () => {
    const read = readerOf(
      page({ items: ['a'], nextCursor: 'c-2' }),
      page({ items: ['b'], nextCursor: null }),
    );
    const { result } = renderPages({ read, subject: 'x', version: 0 });
    expect(result.current.phase).toEqual({ kind: 'loading' });

    await waitFor(() =>
      expect(result.current.phase).toEqual({ kind: 'ready' }),
    );
    act(() => result.current.loadMore());
    expect(result.current.loadingMore).toBe(true);

    await waitFor(() => expect(result.current.items).toEqual(['a', 'b']));
    expect(result.current.hasMore).toBe(false);
    expect(read).toHaveBeenLastCalledWith('c-2');
  });

  it('mostra a falha da primeira leitura e lê de novo quando pedem', async () => {
    const read = readerOf(FAILED, page({ items: ['a'], nextCursor: null }));
    const { result } = renderPages({ read, subject: 'x', version: 0 });

    await waitFor(() =>
      expect(result.current.phase).toEqual({
        kind: 'failed',
        message: 'Falhou.',
      }),
    );
    act(() => result.current.retry());

    await waitFor(() =>
      expect(result.current.phase).toEqual({ kind: 'ready' }),
    );
    expect(result.current.items).toEqual(['a']);
  });

  it('na nova versão, relê do começo mantendo o que já estava na tela se falhar', async () => {
    const read = readerOf(page({ items: ['a'], nextCursor: null }), FAILED);
    const { result, rerender } = renderPages({
      read,
      subject: 'x',
      version: 0,
    });
    await waitFor(() => expect(result.current.items).toEqual(['a']));

    rerender({ read, subject: 'x', version: 1 });
    expect(result.current.items).toEqual(['a']);

    await waitFor(() => expect(result.current.phase.kind).toBe('failed'));
    expect(result.current.items).toEqual(['a']);
  });

  it('na nova versão, relê as mesmas páginas que a tela já mostrava', async () => {
    const read = readerOf(
      page({ items: ['a'], nextCursor: 'c-2' }),
      page({ items: ['b'], nextCursor: 'c-3' }),
      page({ items: ['a2'], nextCursor: 'c-2' }),
      page({ items: ['b2'], nextCursor: 'c-3' }),
    );
    const { result, rerender } = renderPages({
      read,
      subject: 'x',
      version: 0,
    });
    await waitFor(() => expect(result.current.items).toEqual(['a']));
    act(() => result.current.loadMore());
    await waitFor(() => expect(result.current.items).toEqual(['a', 'b']));

    rerender({ read, subject: 'x', version: 1 });

    await waitFor(() => expect(result.current.items).toEqual(['a2', 'b2']));
    expect(result.current.hasMore).toBe(true);
  });

  it('volta ao carregamento quando muda o assunto e descarta a resposta velha', async () => {
    const read = readerOf(page({ items: ['a'], nextCursor: null }), FAILED);
    const { result, rerender } = renderPages({
      read,
      subject: 'x',
      version: 0,
    });
    rerender({ read, subject: 'y', version: 0 });
    expect(result.current.phase).toEqual({ kind: 'loading' });

    await waitFor(() => expect(result.current.phase.kind).toBe('failed'));
    expect(result.current.items).toEqual([]);
  });

  it('guarda a falha da página seguinte sem perder a primeira', async () => {
    const read = readerOf(page({ items: ['a'], nextCursor: 'c-2' }), FAILED);
    const { result } = renderPages({ read, subject: 'x', version: 0 });
    await waitFor(() =>
      expect(result.current.phase).toEqual({ kind: 'ready' }),
    );

    act(() => result.current.loadMore());
    act(() => result.current.loadMore());

    await waitFor(() => expect(result.current.moreFailure).toBe('Falhou.'));
    expect(result.current.items).toEqual(['a']);
    expect(read).toHaveBeenCalledTimes(2);
  });

  it('não pede a página seguinte quando não há mais', async () => {
    const read = readerOf(page({ items: ['a'], nextCursor: null }));
    const { result } = renderPages({ read, subject: 'x', version: 0 });
    await waitFor(() =>
      expect(result.current.phase).toEqual({ kind: 'ready' }),
    );

    act(() => result.current.loadMore());

    expect(read).toHaveBeenCalledTimes(1);
  });
});

describe('singlePage', () => {
  it('põe a lista inteira numa página só e repassa a falha', () => {
    expect(singlePage({ ok: true, value: ['a'] })).toEqual(
      page({ items: ['a'], nextCursor: null }),
    );
    const failed: Reading<readonly string[]> = { ok: false, message: 'Não.' };
    expect(singlePage(failed)).toBe(failed);
  });
});
