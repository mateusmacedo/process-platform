import { act, fireEvent, render, screen, within } from '@testing-library/react';

import type { CardTypeFieldsRefusal } from '../board-commands';
import type { Board, CardFieldDefinition } from '../model/board';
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

function dialogCommands() {
  return {
    createCardType: vi.fn(() => Promise.resolve<string | undefined>('type-3')),
    updateCardType: vi.fn(),
    defineCardTypeFields: vi.fn(() =>
      Promise.resolve<CardTypeFieldsRefusal | undefined>(undefined),
    ),
    removeCardType: vi.fn(),
  };
}

function renderDialog(board: Board = boardWithTypes()) {
  const commands = dialogCommands();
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
  it('diz quantos cards usam cada tipo e só deixa excluir o que ninguém usa', async () => {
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
    await act(() => Promise.resolve());

    expect(commands.removeCardType).toHaveBeenCalledWith('asset');
  });

  it('renomeia e troca a cor do tipo', async () => {
    const commands = renderDialog();

    fireEvent.change(screen.getByLabelText('Nome do tipo Pedido'), {
      target: { value: 'Pedido de compra' },
    });
    await act(() => Promise.resolve());
    fireEvent.change(screen.getByLabelText('Cor do tipo Pedido'), {
      target: { value: 'warning' },
    });
    await act(() => Promise.resolve());

    expect(commands.updateCardType.mock.calls).toEqual([
      [{ typeId: 'order', patch: { name: 'Pedido de compra' } }],
      [{ typeId: 'order', patch: { color: 'warning' } }],
    ]);
  });

  it('cria um tipo e avisa quando o nome já existe', async () => {
    const commands = renderDialog();
    const name = screen.getByLabelText('Nome do novo tipo');

    fireEvent.change(name, { target: { value: 'Serviço' } });
    await act(() => Promise.resolve());
    fireEvent.click(screen.getByRole('button', { name: 'Criar' }));
    await act(() => Promise.resolve());
    expect(commands.createCardType).toHaveBeenCalledWith({
      name: 'Serviço',
      color: 'primary',
    });

    commands.createCardType.mockReturnValueOnce(Promise.resolve(undefined));
    fireEvent.change(name, { target: { value: 'Pedido' } });
    await act(() => Promise.resolve());
    fireEvent.click(screen.getByRole('button', { name: 'Criar' }));
    await act(() => Promise.resolve());
    expect(screen.getByText('Já existe um tipo com esse nome.')).toBeTruthy();
  });

  it('no quadro guardado no navegador, não oferece os campos do tipo', () => {
    renderDialog();

    expect(screen.queryByRole('button', { name: /^Campos/ })).toBeNull();
  });

  it('abre os campos de um tipo do serviço por vez', async () => {
    const fields: readonly CardFieldDefinition[] = [
      { name: 'valor', title: 'Valor', type: 'number', required: true },
    ];
    const board = boardWithTypes();
    renderDialog({
      ...board,
      config: {
        ...board.config,
        cardTypes: [
          { id: 'order', name: 'Pedido', color: 'primary', fields },
          { id: 'asset', name: 'Patrimônio', color: 'success', fields: [] },
        ],
      },
    });
    const orderFields = screen.getByRole('button', {
      name: 'Campos do tipo Pedido (1)',
    });

    fireEvent.click(orderFields);
    await act(() => Promise.resolve());

    expect(orderFields.getAttribute('aria-expanded')).toBe('true');
    expect(
      screen.getByRole('group', { name: 'Campos de Pedido' }).textContent,
    ).toContain('Valor');

    fireEvent.click(
      screen.getByRole('button', { name: 'Campos do tipo Patrimônio (0)' }),
    );
    await act(() => Promise.resolve());

    expect(
      screen.queryByRole('group', { name: 'Campos de Pedido' }),
    ).toBeNull();
    expect(
      screen.getByRole('group', { name: 'Campos de Patrimônio' }).textContent,
    ).toContain('Este tipo ainda não tem campos.');

    fireEvent.click(
      screen.getByRole('button', { name: 'Campos do tipo Patrimônio (0)' }),
    );
    await act(() => Promise.resolve());

    expect(
      screen.queryByRole('group', { name: 'Campos de Patrimônio' }),
    ).toBeNull();
  });

  it('volta o nome ao do tipo ao sair do campo, segue o nome mudado fora e fecha pelo cabeçalho', async () => {
    const onClose = vi.fn();
    const board = boardWithTypes();
    const dialogOf = (shown: Board) => (
      <CardTypesDialog
        visible
        board={shown}
        commands={dialogCommands()}
        onClose={onClose}
        onClosed={vi.fn()}
      />
    );
    const view = render(dialogOf(board));
    const name = screen.getByLabelText(
      'Nome do tipo Pedido',
    ) as HTMLInputElement;

    fireEvent.change(name, { target: { value: '' } });
    fireEvent.blur(name);
    await act(() => Promise.resolve());

    expect(name.value).toBe('Pedido');

    view.rerender(
      dialogOf({
        ...board,
        config: {
          ...board.config,
          cardTypes: [{ id: 'order', name: 'Encomenda', color: 'primary' }],
        },
      }),
    );
    await act(() => Promise.resolve());

    expect(
      (screen.getByLabelText('Nome do tipo Encomenda') as HTMLInputElement)
        .value,
    ).toBe('Encomenda');

    fireEvent.click(screen.getByRole('button', { name: 'Close' }));
    await act(() => Promise.resolve());

    expect(onClose).toHaveBeenCalledTimes(1);
  });

  it('mostra o catálogo vazio', async () => {
    renderDialog(createBoard({ lanes: [] }));

    expect(screen.getByText('Nenhum tipo ainda.')).toBeTruthy();
  });
});
