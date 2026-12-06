import { act, renderHook } from '@testing-library/react';

import type { Reading, ReadPage } from './store/board-store';
import {
  type PageReader,
  singlePage,
  type UseReadPagesParams,
  useReadPages,
} from './use-read-pages';

type Page = Reading<ReadPage<string>>;

function page(items: readonly string[], nextCursor: string | null): Page {
  return { ok: true, value: { items, nextCursor } };
}

const FAILED: Page = { ok: false, message: 'Falhou.' };

/** Leitor que responde, em ordem, as páginas dadas. */
function readerOf(...answers: readonly Page[]) {
  const queue = [...answers];
  return vi.fn<PageReader<string>>(() =>
    Promise.resolve(queue.shift() ?? page([], null)),
  );
}

async function flush(): Promise<void> {
  await act(() => Promise.resolve());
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
    const read = readerOf(page(['a'], 'c-2'), page(['b'], null));
    const { result } = renderPages({ read, subject: 'x', version: 0 });
    expect(result.current.phase).toEqual({ kind: 'loading' });

    await flush();
    act(() => result.current.loadMore());
    expect(result.current.loadingMore).toBe(true);
    await flush();

    expect(result.current.items).toEqual(['a', 'b']);
    expect(result.current.hasMore).toBe(false);
    expect(read).toHaveBeenLastCalledWith('c-2');
  });

  it('mostra a falha da primeira leitura e lê de novo quando pedem', async () => {
    const read = readerOf(FAILED, page(['a'], null));
    const { result } = renderPages({ read, subject: 'x', version: 0 });

    await flush();
    expect(result.current.phase).toEqual({
      kind: 'failed',
      message: 'Falhou.',
    });
    act(() => result.current.retry());
    await flush();

    expect(result.current.phase).toEqual({ kind: 'ready' });
    expect(result.current.items).toEqual(['a']);
  });

  it('na nova versão, relê do começo mantendo o que já estava na tela se falhar', async () => {
    const read = readerOf(page(['a'], null), FAILED);
    const { result, rerender } = renderPages({
      read,
      subject: 'x',
      version: 0,
    });
    await flush();

    rerender({ read, subject: 'x', version: 1 });
    expect(result.current.items).toEqual(['a']);
    await flush();

    expect(result.current.items).toEqual(['a']);
    expect(result.current.phase.kind).toBe('failed');
  });

  it('volta ao carregamento quando muda o assunto e descarta a resposta velha', async () => {
    const read = readerOf(page(['a'], null), FAILED);
    const { result, rerender } = renderPages({
      read,
      subject: 'x',
      version: 0,
    });
    rerender({ read, subject: 'y', version: 0 });
    expect(result.current.phase).toEqual({ kind: 'loading' });

    await flush();

    expect(result.current.items).toEqual([]);
    expect(result.current.phase.kind).toBe('failed');
  });

  it('guarda a falha da página seguinte sem perder a primeira', async () => {
    const read = readerOf(page(['a'], 'c-2'), FAILED);
    const { result } = renderPages({ read, subject: 'x', version: 0 });
    await flush();

    act(() => result.current.loadMore());
    act(() => result.current.loadMore());
    await flush();

    expect(result.current.items).toEqual(['a']);
    expect(result.current.moreFailure).toBe('Falhou.');
    expect(read).toHaveBeenCalledTimes(2);
  });

  it('não pede a página seguinte quando não há mais', async () => {
    const read = readerOf(page(['a'], null));
    const { result } = renderPages({ read, subject: 'x', version: 0 });
    await flush();

    act(() => result.current.loadMore());

    expect(read).toHaveBeenCalledTimes(1);
  });
});

describe('singlePage', () => {
  it('põe a lista inteira numa página só e repassa a falha', () => {
    expect(singlePage({ ok: true, value: ['a'] })).toEqual(page(['a'], null));
    const failed: Reading<readonly string[]> = { ok: false, message: 'Não.' };
    expect(singlePage(failed)).toBe(failed);
  });
});
