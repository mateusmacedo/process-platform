import { fireEvent, within } from '@testing-library/react';

import {
  cardItem,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
import type { Board, BoardLane } from './model/board';
import { createBoard } from './model/board-state';
import { settle } from './service-screen-test-kit';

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

function dataBoard(): Board {
  return createBoard({ lanes });
}

async function openAndSettle(title: string): Promise<void> {
  openCard(title);
  await settle();
}

/** A cor do selo que contém o texto; a cor não tem papel nem rótulo para o leitor de tela. */
function badgeClassOf(element: HTMLElement): string | undefined {
  return element.closest('.badge')?.className;
}

describe('ServiceKanbanBoard: código, prazo e checklist do card', () => {
  afterEach(() => {
    vi.useRealTimers();
    localStorage.clear();
  });

  it('mostra o código de cada card na ordem do quadro', async () => {
    await renderBoard(dataBoard());

    expect(within(cardItem('Item A')).getByText('QD-1')).toBeTruthy();
    expect(within(cardItem('Item B')).getByText('QD-2')).toBeTruthy();
  });

  it('define o prazo, mostra a situação e marca como cumprido', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 10, 24, 12));
    await renderBoard(dataBoard());
    await openAndSettle('Item B');
    const date = within(detailsPanel()).getByLabelText('Data do prazo');
    const done = within(detailsPanel()).getByRole('checkbox', {
      name: 'Prazo cumprido',
    }) as HTMLInputElement;
    expect(done.disabled).toBe(true);

    fireEvent.change(date, { target: { value: '2026-11-20' } });
    await settle();
    expect(within(detailsPanel()).getByText('Atrasado.')).toBeTruthy();
    expect(
      badgeClassOf(within(cardItem('Item B')).getByText('20 de nov.')),
    ).toContain('text-bg-danger');

    fireEvent.change(date, { target: { value: '2026-11-24' } });
    await settle();
    expect(within(detailsPanel()).getByText('Vence hoje.')).toBeTruthy();

    fireEvent.click(
      within(detailsPanel()).getByRole('checkbox', { name: 'Prazo cumprido' }),
    );
    await settle();
    expect(within(detailsPanel()).getByText('Cumprido.')).toBeTruthy();
    expect(within(cardItem('Item B')).getByText(', cumprido')).toBeTruthy();

    fireEvent.change(date, { target: { value: '2026-12-01' } });
    await settle();
    fireEvent.change(date, { target: { value: '' } });
    await settle();
    expect(within(cardItem('Item B')).queryByText(/Prazo:/)).toBeNull();
  });

  it('inclui, marca e remove itens do checklist, com o progresso no card', async () => {
    await renderBoard(dataBoard());
    await openAndSettle('Item B');
    fireEvent.click(
      within(detailsPanel()).getByRole('button', { name: 'Adicionar item' }),
    );
    const input = within(detailsPanel()).getByRole('textbox', {
      name: 'Texto do novo item do checklist',
    });
    fireEvent.change(input, { target: { value: 'Passo 1' } });
    fireEvent.submit(input);
    await settle();
    fireEvent.change(input, { target: { value: 'Passo 2' } });
    fireEvent.submit(input);
    await settle();

    expect(within(detailsPanel()).getByText('0 de 2')).toBeTruthy();
    expect(
      within(cardItem('Item B')).getByText('Checklist: 0 de 2 itens feitos'),
    ).toBeTruthy();

    fireEvent.click(
      within(detailsPanel()).getByRole('checkbox', { name: 'Passo 1' }),
    );
    await settle();
    fireEvent.click(
      within(detailsPanel()).getByRole('checkbox', { name: 'Passo 2' }),
    );
    await settle();
    expect(within(detailsPanel()).getByText('2 de 2')).toBeTruthy();
    expect(
      badgeClassOf(
        within(cardItem('Item B')).getByText('Checklist: 2 de 2 itens feitos'),
      ),
    ).toContain('text-bg-success');

    fireEvent.click(
      within(detailsPanel()).getByRole('button', {
        name: 'Remover o item Passo 1',
      }),
    );
    await settle();
    fireEvent.click(
      within(detailsPanel()).getByRole('button', {
        name: 'Remover o item Passo 2',
      }),
    );
    await settle();
    expect(within(cardItem('Item B')).queryByText(/Checklist:/)).toBeNull();
  });
});
