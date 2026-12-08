import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import {
  cardItem,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
import { cardTitles } from './lane-screen-test-kit';
import type { Board, BoardLane } from './model/board';
import { createBoard } from './model/board-state';
import { ServiceKanbanBoard } from './service-kanban-board';
import { boardOnScreen, readingsDone } from './service-screen-test-kit';
import { setupStore } from './store/command-store-test-kit';

const lanes: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      { id: 'a', title: 'Item A', description: 'Descrição do A' },
      { id: 'b', title: 'Item B', parentId: 'a' },
    ],
  },
  {
    id: 'doing',
    title: 'Em andamento',
    cards: [{ id: 'c', title: 'Item C', parentId: 'b' }],
  },
  { id: 'done', title: 'Concluído', cards: [{ id: 'd', title: 'Item D' }] },
];

/** A hierarquia Item A > Item B > Item C, e o Item D solto. */
function hierarchyBoard(): Board {
  return createBoard({ lanes });
}

async function openDetailsOf(title: string): Promise<void> {
  openCard(title);
  await waitFor(() => expect(field('Título').value).toBe(title));
  await readingsDone();
}

function field(name: string): HTMLInputElement | HTMLSelectElement {
  return within(detailsPanel()).getByLabelText(name) as
    | HTMLInputElement
    | HTMLSelectElement;
}

function optionLabels(select: HTMLSelectElement): string[] {
  return Array.from(select.options, (option) => option.textContent ?? '');
}

/** O card aberto no painel fica destacado; o destaque não tem papel nem rótulo para o leitor de tela. */
function isHighlighted(title: string): boolean {
  return cardItem(title).classList.contains('kanban-card--open');
}

function cardButton(title: string): HTMLElement {
  return within(cardItem(title)).getByRole('button', { name: title });
}

describe('ServiceKanbanBoard: detalhes e hierarquia', () => {
  afterEach(() => localStorage.clear());

  it('mostra o pai e a quantidade de filhos contada pelo serviço na face do card', async () => {
    await renderBoard({ board: hierarchyBoard() });

    expect(
      within(cardItem('Item B')).getByText('Filho de Item A'),
    ).toBeTruthy();
    expect(within(cardItem('Item A')).getByText('1 filho')).toBeTruthy();
    expect(within(cardItem('Item D')).queryByText(/filho/)).toBeNull();
  });

  it('abre os detalhes com o clique, destaca o card e leva o foco ao painel', async () => {
    await renderBoard({ board: hierarchyBoard() });
    await openDetailsOf('Item A');

    expect(isHighlighted('Item A')).toBe(true);
    expect(field('Título').value).toBe('Item A');
    expect(field('Descrição').value).toBe('Descrição do A');
    expect(field('Coluna').value).toBe('todo');
    await waitFor(() => expect(document.activeElement).toBe(detailsPanel()));
  });

  it('fecha pelo botão ou pelo Esc e devolve o foco ao card', async () => {
    await renderBoard({ board: hierarchyBoard() });
    await openDetailsOf('Item D');
    fireEvent.click(
      within(detailsPanel()).getByRole('button', {
        name: 'Fechar os detalhes',
      }),
    );

    expect(isHighlighted('Item D')).toBe(false);
    expect(document.activeElement).toBe(cardButton('Item D'));

    await openDetailsOf('Item C');
    await waitFor(() => expect(document.activeElement).toBe(detailsPanel()));
    fireEvent.keyDown(detailsPanel(), { key: 'Escape' });
    await waitFor(() =>
      expect(document.activeElement).toBe(cardButton('Item C')),
    );
  });

  it('edita título e descrição, e o título vazio não chega ao quadro', async () => {
    await renderBoard({ board: hierarchyBoard() });
    await openDetailsOf('Item D');

    fireEvent.change(field('Título'), { target: { value: 'Item D2 ' } });
    await waitFor(() => expect(cardTitles('Concluído')).toEqual(['Item D2']));

    fireEvent.change(field('Título'), { target: { value: '' } });
    expect(
      await within(detailsPanel()).findByText('O título não pode ficar vazio.'),
    ).toBeTruthy();
    expect(cardTitles('Concluído')).toEqual(['Item D2']);
    fireEvent.blur(field('Título'));
    expect(field('Título').value).toBe('Item D2');

    fireEvent.change(field('Descrição'), { target: { value: 'Linha 1 ' } });
    await waitFor(() =>
      expect(within(cardItem('Item D2')).getByText('Linha 1')).toBeTruthy(),
    );
  });

  it('troca a coluna do card pelo painel', async () => {
    await renderBoard({ board: hierarchyBoard() });
    await openDetailsOf('Item A');
    fireEvent.change(field('Coluna'), { target: { value: 'done' } });

    await waitFor(() => {
      expect(cardTitles('Concluído')).toEqual(['Item D', 'Item A']);
      expect(field('Coluna').value).toBe('done');
    });
  });

  it('oferece como pai só os cards que não fecham ciclo e troca o pai', async () => {
    await renderBoard({ board: hierarchyBoard() });
    await openDetailsOf('Item A');
    expect(optionLabels(field('Card pai') as HTMLSelectElement)).toEqual([
      'Nenhum',
      'Item D (Concluído)',
    ]);

    await openDetailsOf('Item D');
    fireEvent.change(field('Card pai'), { target: { value: 'c' } });
    expect(
      await within(cardItem('Item D')).findByText('Filho de Item C'),
    ).toBeTruthy();

    fireEvent.change(field('Card pai'), { target: { value: '' } });
    await waitFor(() =>
      expect(within(cardItem('Item D')).queryByText(/Filho de/)).toBeNull(),
    );
  });

  it('navega pelo caminho até a raiz e pelos filhos, com o foco no painel', async () => {
    await renderBoard({ board: hierarchyBoard() });
    await openDetailsOf('Item C');

    const path = within(detailsPanel()).getByRole('navigation', {
      name: 'Caminho do card na hierarquia',
    });
    expect(path.textContent).toBe('Item AItem BItem C');
    expect(within(detailsPanel()).getByText('Nenhum card filho.')).toBeTruthy();

    fireEvent.click(within(path).getByRole('button', { name: 'Item A' }));
    await waitFor(() => expect(field('Título').value).toBe('Item A'));
    await readingsDone();
    await waitFor(() => expect(document.activeElement).toBe(detailsPanel()));

    const children = within(detailsPanel()).getByRole('region', {
      name: /^Cards filhos/,
    });
    expect(within(children).getByRole('listitem').textContent).toBe(
      'Item B (A fazer)',
    );
    fireEvent.click(within(children).getByRole('button', { name: 'Item B' }));
    await waitFor(() => expect(field('Título').value).toBe('Item B'));
  });

  it('cria cards filhos na coluna do pai, e o Esc fecha só o campo', async () => {
    await renderBoard({ board: hierarchyBoard() });
    await openDetailsOf('Item C');
    fireEvent.click(
      within(detailsPanel()).getByRole('button', { name: 'Criar card filho' }),
    );
    const input = within(detailsPanel()).getByRole('textbox', {
      name: 'Título do novo card filho, na coluna Em andamento',
    });
    fireEvent.change(input, { target: { value: 'Sub 1' } });
    fireEvent.submit(input);
    await waitFor(() =>
      expect(cardTitles('Em andamento')).toEqual(['Item C', 'Sub 1']),
    );
    fireEvent.change(input, { target: { value: 'Sub 2' } });
    fireEvent.submit(input);
    await waitFor(() => {
      expect(cardTitles('Em andamento')).toEqual(['Item C', 'Sub 1', 'Sub 2']);
      expect(
        within(cardItem('Sub 2')).getByText('Filho de Item C'),
      ).toBeTruthy();
      expect(within(cardItem('Item C')).getByText('2 filhos')).toBeTruthy();
    });
    fireEvent.keyDown(input, { key: 'Escape' });

    expect(field('Título').value).toBe('Item C');
    expect(document.activeElement).toBe(
      within(detailsPanel()).getByRole('button', { name: 'Criar card filho' }),
    );
  });

  it('sem os outros quadros do espaço, o card não mostra a seção de relações', async () => {
    const { store } = setupStore();
    render(<ServiceKanbanBoard store={store} storageKey="t" boardId="b-1" />);
    await boardOnScreen();

    openCard('Papel');
    await screen.findByRole('dialog', { name: 'Detalhes do card' });
    await readingsDone();

    expect(detailsPanel()).toBeTruthy();
    expect(
      screen.queryByRole('heading', { name: 'Relações com outros quadros' }),
    ).toBeNull();
  });
});
