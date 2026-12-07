import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import {
  cardItem,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
import type { Board, BoardLabel, BoardLane } from './model/board';
import { createBoard } from './model/board-state';
import { settle } from './service-screen-test-kit';

const labels: readonly BoardLabel[] = [
  { id: 'l1', name: 'Urgente', color: 'danger' },
];

const lanes: readonly BoardLane[] = [
  {
    id: 'todo',
    title: 'A fazer',
    cards: [
      { id: 'a', title: 'Item A', labelIds: ['l1'] },
      { id: 'b', title: 'Item B' },
    ],
  },
];

function labeledBoard(): Board {
  return createBoard({ lanes, labels });
}

interface LabelOnCardParams {
  readonly cardTitle: string;
  readonly label: string;
}

/** A cor da etiqueta na face do card; a cor não tem papel nem rótulo para o leitor de tela. */
function labelClassOf(params: LabelOnCardParams): string {
  return within(cardItem(params.cardTitle)).getByText(params.label).className;
}

function labelsButton(): HTMLElement {
  return screen.getByRole('button', { name: /^Etiquetas/ });
}

async function openLabelCatalog(): Promise<HTMLElement> {
  fireEvent.click(labelsButton());
  await settle();
  fireEvent.click(screen.getByRole('button', { name: 'Gerenciar etiquetas' }));
  await settle();
  return screen.findByRole('dialog', { name: 'Etiquetas do quadro' });
}

describe('ServiceKanbanBoard: etiquetas', () => {
  afterEach(() => localStorage.clear());

  it('marca, desmarca e cria etiquetas no painel', async () => {
    await renderBoard(labeledBoard());
    openCard('Item B');
    await settle();
    const field = within(detailsPanel()).getByRole('group', {
      name: 'Etiquetas',
    });
    fireEvent.click(within(field).getByRole('checkbox', { name: 'Urgente' }));
    await settle();
    expect(within(cardItem('Item B')).getByText('Urgente')).toBeTruthy();
    fireEvent.click(within(field).getByRole('checkbox', { name: 'Urgente' }));
    await settle();
    expect(within(cardItem('Item B')).queryByText('Urgente')).toBeNull();

    const name = within(field).getByRole('textbox', {
      name: 'Nome da nova etiqueta',
    });
    fireEvent.submit(name);
    await settle();
    expect(within(field).getByText('Dê um nome à etiqueta.')).toBeTruthy();
    fireEvent.change(name, { target: { value: 'urgente' } });
    fireEvent.submit(name);
    await settle();
    expect(
      within(field).getByText('Já existe uma etiqueta com esse nome.'),
    ).toBeTruthy();

    fireEvent.change(name, { target: { value: 'Ideia' } });
    fireEvent.change(
      within(field).getByRole('combobox', { name: 'Cor da nova etiqueta' }),
      { target: { value: 'info' } },
    );
    fireEvent.submit(name);
    await settle();
    expect(labelClassOf({ cardTitle: 'Item B', label: 'Ideia' })).toContain(
      'text-bg-info',
    );
    expect((name as HTMLInputElement).value).toBe('');
  });

  it('renomeia, recolore, cria e exclui etiquetas no catálogo', async () => {
    await renderBoard(labeledBoard());
    const dialog = await openLabelCatalog();

    const nameField = within(dialog).getByRole('textbox', {
      name: 'Nome da etiqueta Urgente',
    });
    fireEvent.change(nameField, { target: { value: '' } });
    await settle();
    expect(within(cardItem('Item A')).getByText('Urgente')).toBeTruthy();
    fireEvent.change(nameField, { target: { value: 'Crítica' } });
    await settle();
    expect(within(cardItem('Item A')).getByText('Crítica')).toBeTruthy();
    fireEvent.blur(nameField);

    fireEvent.change(
      within(dialog).getByRole('combobox', { name: 'Cor da etiqueta Crítica' }),
      { target: { value: 'warning' } },
    );
    await settle();
    expect(labelClassOf({ cardTitle: 'Item A', label: 'Crítica' })).toContain(
      'text-bg-warning',
    );

    const newName = within(dialog).getByRole('textbox', {
      name: 'Nome da nova etiqueta',
    });
    fireEvent.change(newName, { target: { value: 'Ideia' } });
    fireEvent.submit(newName);
    await settle();
    expect(
      within(dialog).getByRole('textbox', { name: 'Nome da etiqueta Ideia' }),
    ).toBeTruthy();

    fireEvent.click(
      within(dialog).getByRole('button', {
        name: 'Excluir a etiqueta Crítica',
      }),
    );
    await settle();
    expect(within(cardItem('Item A')).queryByText('Crítica')).toBeNull();

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Excluir a etiqueta Ideia' }),
    );
    await settle();
    expect(within(dialog).getByText('Nenhuma etiqueta ainda.')).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Fechar' }));
    await settle();
    await waitFor(() => expect(document.activeElement).toBe(labelsButton()));
  });
});
