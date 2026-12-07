import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { announcement, cardItem, renderBoard } from './board-screen-test-kit';
import { fireDrag } from './drag-test-utils';
import { lane } from './lane-screen-test-kit';
import type { Board, BoardLabel, BoardLane } from './model/board';
import { createBoard } from './model/board-state';
import { settle } from './service-screen-test-kit';

const labels: readonly BoardLabel[] = [
  { id: 'l1', name: 'Urgente', color: 'danger' },
  { id: 'l2', name: 'Ideia', color: 'info' },
];

const lanes: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      { id: 'a', title: 'Revisão do contrato', labelIds: ['l1'] },
      { id: 'b', title: 'Outro', description: 'Ação pendente' },
    ],
  },
  {
    id: 'doing',
    title: 'Em andamento',
    cards: [{ id: 'c', title: 'Item C', labelIds: ['l2'] }],
  },
  { id: 'done', title: 'Concluído', cards: [] },
];

function labeledBoard(): Board {
  return createBoard({ lanes, labels });
}

/** O card fora da busca ou do filtro fica esmaecido, e o leitor de tela ouve o aviso. */
function dimmed(title: string): boolean {
  return within(cardItem(title)).queryByText('Fora da busca.') !== null;
}

function labelsButton(): HTMLElement {
  return screen.getByRole('button', { name: /^Etiquetas/ });
}

/** O menu do filtro de etiquetas, ao lado do botão que o abre. */
function filterMenu(): HTMLElement {
  return labelsButton().parentElement as HTMLElement;
}

function isCollapsed(laneName: string): boolean {
  const expand = screen.queryByRole('button', {
    name: `Expandir a coluna ${laneName}`,
  });
  return expand !== null;
}

/** A coluna recolhida destaca a faixa sob o card arrastado; o destaque não tem papel nem rótulo para o leitor de tela. */
function isDropTarget(laneName: string): boolean {
  return lane(laneName).classList.contains('kanban-lane--drop-target');
}

function laneHeading(laneName: string): HTMLElement {
  return within(lane(laneName)).getByRole('heading', { level: 2 });
}

/** Recolhe a coluna pelo menu e espera o foco chegar ao título dela, que vai no quadro seguinte da tela. */
async function collapseLane(laneName: string): Promise<void> {
  fireEvent.click(
    screen.getByRole('button', { name: `Ações da coluna ${laneName}` }),
  );
  fireEvent.click(
    within(lane(laneName)).getByRole('button', { name: 'Recolher coluna' }),
  );
  await settle();
  await waitFor(() =>
    expect(document.activeElement).toBe(laneHeading(laneName)),
  );
}

describe('ServiceKanbanBoard: encontrar cards', () => {
  afterEach(() => localStorage.clear());

  it('esmaece os cards fora da busca, sem acento nem maiúscula, e mostra a contagem', async () => {
    await renderBoard(labeledBoard());
    const search = screen.getByRole('searchbox', { name: 'Buscar cards' });
    fireEvent.change(search, { target: { value: 'ACAO' } });
    await settle();

    expect(dimmed('Outro')).toBe(false);
    expect(dimmed('Revisão do contrato')).toBe(true);
    expect(screen.getByText('1 de 3 cards')).toBeTruthy();
    expect(within(cardItem('Item C')).getByText('Fora da busca.')).toBeTruthy();

    fireEvent.change(search, { target: { value: 'urgente' } });
    await settle();
    expect(dimmed('Revisão do contrato')).toBe(false);

    fireEvent.keyDown(search, { key: 'Escape' });
    await settle();
    expect((search as HTMLInputElement).value).toBe('');
    expect(screen.queryByText(/de 3 cards/)).toBeNull();
    fireEvent.keyDown(search, { key: 'Escape' });
  });

  it('vai para a busca com a barra, mas não dentro de um campo', async () => {
    await renderBoard(labeledBoard());
    const search = screen.getByRole('searchbox', { name: 'Buscar cards' });
    fireEvent.keyDown(document.body, { key: '/' });
    expect(document.activeElement).toBe(search);

    fireEvent.click(
      within(lane('Concluído')).getByRole('button', { name: 'Adicionar card' }),
    );
    const input = screen.getByRole('textbox', {
      name: 'Título do novo card em Concluído',
    });
    fireEvent.keyDown(input, { key: '/' });
    expect(document.activeElement).toBe(input);
  });

  it('filtra por etiqueta, limpa o filtro e leva ao catálogo', async () => {
    await renderBoard(labeledBoard());
    fireEvent.click(labelsButton());
    fireEvent.click(
      within(filterMenu()).getByRole('checkbox', { name: 'Ideia' }),
    );
    await settle();

    expect(dimmed('Item C')).toBe(false);
    expect(dimmed('Outro')).toBe(true);
    expect(labelsButton().textContent).toContain('1 no filtro');

    fireEvent.click(
      within(filterMenu()).getByRole('checkbox', { name: 'Urgente' }),
    );
    await settle();
    expect(dimmed('Revisão do contrato')).toBe(false);
    fireEvent.click(
      within(filterMenu()).getByRole('checkbox', { name: 'Urgente' }),
    );
    await settle();
    expect(dimmed('Revisão do contrato')).toBe(true);

    fireEvent.click(
      within(filterMenu()).getByRole('button', { name: 'Limpar filtro' }),
    );
    await settle();
    expect(dimmed('Outro')).toBe(false);

    fireEvent.click(
      within(filterMenu()).getByRole('button', { name: 'Gerenciar etiquetas' }),
    );
    expect(
      await screen.findByRole('dialog', { name: 'Etiquetas do quadro' }),
    ).toBeTruthy();
  });

  it('avisa quando o quadro não tem etiquetas', async () => {
    await renderBoard(createBoard({ lanes }));

    expect(
      within(filterMenu()).getByText('Nenhuma etiqueta no quadro.'),
    ).toBeTruthy();
  });

  it('recolhe e expande a coluna, com o foco no título dela', async () => {
    await renderBoard(labeledBoard());
    await collapseLane('Concluído');

    expect(isCollapsed('Concluído')).toBe(true);
    expect(
      within(lane('Concluído')).queryByRole('button', {
        name: 'Adicionar card',
      }),
    ).toBeNull();
    expect(announcement()).toBe('Coluna Concluído recolhida.');
    expect(document.activeElement).toBe(laneHeading('Concluído'));

    fireEvent.click(
      screen.getByRole('button', { name: 'Expandir a coluna Concluído' }),
    );
    await settle();
    expect(isCollapsed('Concluído')).toBe(false);
    expect(announcement()).toBe('Coluna Concluído expandida.');
  });

  it('expande a coluna recolhida que recebe um card pelo teclado', async () => {
    await renderBoard(labeledBoard());
    await collapseLane('Concluído');

    const handle = screen.getByRole('button', { name: 'Mover Item C' });
    fireEvent.click(handle);
    fireEvent.keyDown(handle, { key: 'ArrowRight' });
    await settle();

    expect(isCollapsed('Concluído')).toBe(false);
    expect(
      within(lane('Concluído')).getAllByRole('heading', { level: 3 })[0]
        ?.textContent,
    ).toBe('Item C');
    expect(document.activeElement).toBe(
      screen.getByRole('button', { name: 'Mover Item C' }),
    );
  });

  it('aceita card arrastado para a coluna recolhida e destaca a faixa', async () => {
    await renderBoard(labeledBoard());
    await collapseLane('Concluído');

    fireDrag({ kind: 'dragStart', element: cardItem('Outro') });
    fireDrag({ kind: 'dragOver', element: lane('Concluído') });
    expect(isDropTarget('Concluído')).toBe(true);
    fireDrag({ kind: 'drop', element: lane('Concluído') });
    await settle();

    expect(lane('Concluído').textContent).toContain('1');
    expect(
      within(lane('A fazer')).queryByRole('heading', { name: 'Outro' }),
    ).toBeNull();
  });
});
