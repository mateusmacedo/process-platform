import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { failed, succeeded } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import type { RevisionSummary } from '@/shared/api/process-contract';
import { DraftHistoryDialog } from './draft-history-dialog';

function revision(number: number, restoredFrom?: number): RevisionSummary {
  return {
    id: `rev-${number}`,
    number,
    author: 'pessoa-9',
    at: '2026-12-30T12:00:00Z',
    hash: `h-${number}`,
    ...(restoredFrom === undefined ? {} : { restoredFrom }),
  };
}

function show(overrides: object, unsaved = false) {
  const api = { ...fakeProcessApi(), ...overrides };
  const onRestored = vi.fn(async () => undefined);
  const onClose = vi.fn();
  render(
    <DraftHistoryDialog
      source={{ api, workspaceId: 'w-1' }}
      processId="p-1"
      unsaved={() => unsaved}
      canRestore
      onRestored={onRestored}
      onClose={onClose}
    />,
  );
  return { onRestored, onClose };
}

const TWO_PAGES = {
  listRevisionPage: async ({ cursor }: { cursor?: string }) =>
    cursor === undefined
      ? succeeded({
          items: [revision(3, 1), revision(2)],
          nextCursor: 'c',
        })
      : succeeded({ items: [revision(1)], nextCursor: null }),
};

async function askRestore() {
  fireEvent.click(
    await screen.findByRole('button', { name: 'Voltar à revisão 2' }),
  );
}

describe('histórico do rascunho', () => {
  it('lista as revisões, marca a atual e carrega mais', async () => {
    show(TWO_PAGES);

    expect(await screen.findByText('voltada da revisão 1')).toBeDefined();
    expect(screen.getByText('atual')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'Carregar mais' }));

    expect(
      await screen.findByRole('button', { name: 'Voltar à revisão 1' }),
    ).toBeDefined();
    expect(screen.queryByRole('button', { name: 'Carregar mais' })).toBeNull();
  });

  it('mantém a lista e deixa tentar de novo quando carregar mais falha', async () => {
    let failures = 1;
    show({
      listRevisionPage: async ({ cursor }: { cursor?: string }) => {
        if (cursor !== undefined && failures > 0) {
          failures -= 1;
          return failed({ kind: 'server', status: 500 });
        }
        return TWO_PAGES.listRevisionPage({ cursor });
      },
    });
    const more = () => screen.findByRole('button', { name: 'Carregar mais' });

    fireEvent.click(await more());

    expect(await screen.findByRole('alert')).toBeDefined();
    expect(
      screen.getByRole('button', { name: 'Voltar à revisão 2' }),
    ).toBeDefined();
    fireEvent.click(await more());
    expect(
      await screen.findByRole('button', { name: 'Voltar à revisão 1' }),
    ).toBeDefined();
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('diz que só há a revisão 1', async () => {
    show({
      listRevisionPage: async () =>
        succeeded({ items: [revision(1)], nextCursor: null }),
    });

    expect(await screen.findByText(/só tem a revisão 1/)).toBeDefined();
  });

  it('oferece tentar de novo quando a lista não vem', async () => {
    show({
      listRevisionPage: async () => failed({ kind: 'server', status: 500 }),
    });

    expect(
      await screen.findByRole('button', { name: 'Tentar de novo' }),
    ).toBeDefined();
  });

  it('avisa da alteração não gravada, volta e anuncia', async () => {
    const restoreRevision = vi.fn(async () =>
      succeeded({ document: {}, revision: { id: 'rev-4', number: 4 } }),
    );
    const { onRestored } = show({ ...TWO_PAGES, restoreRevision }, true);
    await askRestore();

    expect(
      screen.getByText(/ainda não foi gravada será perdida/),
    ).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: 'Voltar à revisão' }));

    expect(
      await screen.findByText('Rascunho voltou à revisão 2.'),
    ).toBeDefined();
    expect(onRestored).toHaveBeenCalledOnce();
    expect(restoreRevision).toHaveBeenCalledWith(
      expect.objectContaining({ number: 2, revisionId: 'rev-3' }),
    );
  });

  it('explica quando outra pessoa gravou antes', async () => {
    const { onRestored } = show({
      ...TWO_PAGES,
      restoreRevision: async () => failed({ kind: 'conflict', status: 412 }),
    });
    await askRestore();

    fireEvent.click(screen.getByRole('button', { name: 'Voltar à revisão' }));

    expect((await screen.findByRole('alert')).textContent).toContain(
      'gravado por fora desta janela',
    );
    expect(onRestored).not.toHaveBeenCalled();
    fireEvent.click(
      screen.getByRole('button', { name: 'Recarregar o rascunho' }),
    );

    await waitFor(() => expect(onRestored).toHaveBeenCalledOnce());
  });

  it('compara a revisão escolhida com o rascunho salvo', async () => {
    const compareRevisions = vi.fn(async () =>
      failed({ kind: 'server', status: 500 }),
    );
    show({ ...TWO_PAGES, compareRevisions });

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Comparar com a atual: revisão 2',
      }),
    );

    await waitFor(() =>
      expect(compareRevisions).toHaveBeenCalledWith(
        expect.objectContaining({ from: 'r2', to: 'draft' }),
      ),
    );
    expect(await screen.findByRole('alert')).toBeDefined();
  });

  it('põe o foco no título e o devolve a quem abriu', async () => {
    const opener = document.createElement('button');
    document.body.append(opener);
    opener.focus();
    const { onClose } = show(TWO_PAGES);

    await waitFor(() =>
      expect(document.activeElement?.textContent).toBe('Histórico do rascunho'),
    );
    fireEvent.click(await screen.findByRole('button', { name: 'Fechar' }));

    expect(document.activeElement).toBe(opener);
    expect(onClose).toHaveBeenCalled();
    opener.remove();
  });
});
