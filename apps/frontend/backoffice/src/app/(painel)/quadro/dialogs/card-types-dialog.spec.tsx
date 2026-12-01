import { fireEvent, render, screen, within } from '@testing-library/react';

import type { Board } from '../model/board';
import { createBoard } from '../model/board-state';
import { CardTypesDialog } from './card-types-dialog';

function boardWithTypes(): Board {
  const board = createBoard({
    lanes: [
      {
        id: 'a',
        title: 'A',
        cards: [{ id: 'x', title: 'Notebooks', typeId: 'order' }],
      },
    ],
  });
  return {
    ...board,
    config: {
      ...board.config,
      cardTypes: [
        { id: 'order', name: 'Pedido', color: 'primary' },
        { id: 'asset', name: 'Patrimônio', color: 'success' },
      ],
    },
  };
}

function renderDialog(board: Board = boardWithTypes()) {
  const commands = {
    createCardType: vi.fn(() => 'type-3' as string | undefined),
    updateCardType: vi.fn(),
    removeCardType: vi.fn(),
  };
  render(
    <CardTypesDialog
      visible
      board={board}
      commands={commands}
      onClose={vi.fn()}
      onClosed={vi.fn()}
    />,
  );
  return commands;
}

describe('CardTypesDialog', () => {
  it('diz quantos cards usam cada tipo e só deixa excluir o que ninguém usa', () => {
    const commands = renderDialog();
    const dialog = screen.getByRole('dialog', {
      name: 'Tipos de card do quadro',
    });

    expect(within(dialog).getByText('usado por 1 card')).toBeTruthy();
    const removeOrder = within(dialog).getByRole('button', {
      name: 'Excluir o tipo Pedido',
    });
    expect((removeOrder as HTMLButtonElement).disabled).toBe(true);
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Excluir o tipo Patrimônio' }),
    );

    expect(commands.removeCardType).toHaveBeenCalledWith('asset');
  });

  it('renomeia e troca a cor do tipo', () => {
    const commands = renderDialog();

    fireEvent.change(screen.getByLabelText('Nome do tipo Pedido'), {
      target: { value: 'Pedido de compra' },
    });
    fireEvent.change(screen.getByLabelText('Cor do tipo Pedido'), {
      target: { value: 'warning' },
    });

    expect(commands.updateCardType.mock.calls).toEqual([
      [{ typeId: 'order', patch: { name: 'Pedido de compra' } }],
      [{ typeId: 'order', patch: { color: 'warning' } }],
    ]);
  });

  it('cria um tipo e avisa quando o nome já existe', () => {
    const commands = renderDialog();
    const name = screen.getByLabelText('Nome do novo tipo');

    fireEvent.change(name, { target: { value: 'Serviço' } });
    fireEvent.click(screen.getByRole('button', { name: 'Criar' }));
    expect(commands.createCardType).toHaveBeenCalledWith({
      name: 'Serviço',
      color: 'primary',
    });

    commands.createCardType.mockReturnValueOnce(undefined);
    fireEvent.change(name, { target: { value: 'Pedido' } });
    fireEvent.click(screen.getByRole('button', { name: 'Criar' }));
    expect(screen.getByText('Já existe um tipo com esse nome.')).toBeTruthy();
  });

  it('mostra o catálogo vazio', () => {
    renderDialog(createBoard({ lanes: [] }));

    expect(screen.getByText('Nenhum tipo ainda.')).toBeTruthy();
  });
});
