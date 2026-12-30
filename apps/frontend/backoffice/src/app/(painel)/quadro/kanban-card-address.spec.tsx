import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { detailsPanel, openCard, renderBoard } from './board-screen-test-kit';
import type { Board, BoardLane } from './model/board';
import { createBoard } from './model/board-state';
import { readingsDone } from './service-screen-test-kit';

const lanes: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      { id: 'a', title: 'Item A' },
      { id: 'b', title: 'Item B' },
    ],
  },
];

function addressBoard(): Board {
  return createBoard({ lanes });
}

/** O código do card no endereço da página; sem ele, `null`. */
function cardInAddress(): string | null {
  return new URLSearchParams(window.location.search).get('card');
}

function titleField(): HTMLInputElement {
  return within(detailsPanel()).getByLabelText('Título') as HTMLInputElement;
}

async function openDetailsOf(title: string): Promise<void> {
  openCard(title);
  await waitFor(() => expect(titleField().value).toBe(title));
  await readingsDone();
}

describe('ServiceKanbanBoard: endereço do card', () => {
  afterEach(() => {
    window.history.replaceState(null, '', '/');
    Reflect.deleteProperty(navigator, 'clipboard');
    localStorage.clear();
  });

  it('abre o card do endereço e atualiza o endereço ao abrir e fechar', async () => {
    window.history.replaceState(null, '', '/quadro?card=qd-2');
    await renderBoard({ board: addressBoard() });

    await waitFor(() => expect(titleField().value).toBe('Item B'));
    expect(cardInAddress()).toBe('QD-2');

    openCard('Item A');
    await waitFor(() => expect(cardInAddress()).toBe('QD-1'));
    fireEvent.click(
      within(detailsPanel()).getByRole('button', {
        name: 'Fechar os detalhes',
      }),
    );
    await waitFor(() => expect(cardInAddress()).toBeNull());
  });

  it('avisa do card do endereço que não existe', async () => {
    window.history.replaceState(null, '', '/quadro?card=QD-9');
    await renderBoard({ board: addressBoard() });

    expect(
      await screen.findByText('O card QD-9 não existe neste quadro.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Close' }));
    await waitFor(() =>
      expect(
        screen.queryByText('O card QD-9 não existe neste quadro.'),
      ).toBeNull(),
    );
  });

  it('abre só para leitura o card arquivado do endereço', async () => {
    window.history.replaceState(null, '', '/quadro?card=QD-2');
    await renderBoard({
      board: createBoard({
        lanes: [{ id: 'todo', title: 'A fazer', cards: [] }],
        archive: [
          {
            id: 'b',
            archivedAt: '2026-11-24T10:00:00Z',
            cards: [
              { laneId: 'todo', card: { id: 'b', title: 'Item B', number: 2 } },
            ],
          },
        ],
      }),
    });

    expect(
      await screen.findByRole('dialog', { name: 'Card arquivado QD-2' }),
    ).toBeTruthy();
  });

  it('copia o link do card quando o navegador deixa, e avisa quando não deixa', async () => {
    const writeText = vi
      .fn()
      .mockResolvedValueOnce(undefined)
      .mockRejectedValueOnce(new Error('negado'));
    Object.defineProperty(navigator, 'clipboard', {
      value: { writeText },
      configurable: true,
    });
    window.history.replaceState(null, '', '/quadro?espaco=w-1');
    await renderBoard({ board: addressBoard() });
    await openDetailsOf('Item A');

    fireEvent.click(
      within(detailsPanel()).getByRole('button', { name: 'Copiar link' }),
    );
    expect(await screen.findByText('Link do card QD-1 copiado.')).toBeTruthy();
    const copied = new URL(String(writeText.mock.calls[0][0]));
    expect(copied.searchParams.get('card')).toBe('QD-1');
    expect(copied.searchParams.get('espaco')).toBe('w-1');

    fireEvent.click(
      within(detailsPanel()).getByRole('button', { name: 'Copiar link' }),
    );
    expect(
      await screen.findByText('O navegador não deixou copiar o link.'),
    ).toBeTruthy();
  });

  it('esconde o copiar link quando o navegador não oferece a área de transferência', async () => {
    await renderBoard({ board: addressBoard() });
    await openDetailsOf('Item A');

    expect(
      within(detailsPanel()).queryByRole('button', { name: 'Copiar link' }),
    ).toBeNull();
  });
});
