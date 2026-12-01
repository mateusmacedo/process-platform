import { fireEvent, render, screen } from '@testing-library/react';

import type { BoardCard } from '../model/board';
import { CardTypeField } from './card-type-field';

const types = [{ id: 'order', name: 'Pedido', color: 'primary' }] as const;

function renderField(card: BoardCard, withTypes = true) {
  const commands = { setCardType: vi.fn() };
  render(
    <CardTypeField
      card={card}
      types={withTypes ? types : []}
      commands={commands}
    />,
  );
  return commands;
}

describe('CardTypeField', () => {
  it('mostra o tipo padrão para o card sem tipo e troca pelo escolhido', () => {
    const commands = renderField({ id: 'x', title: 'Notebooks' });
    const field = screen.getByLabelText('Tipo') as HTMLSelectElement;

    expect(field.selectedOptions[0]?.textContent).toBe('Cartão');
    fireEvent.change(field, { target: { value: 'order' } });
    fireEvent.change(field, { target: { value: '' } });

    expect(commands.setCardType.mock.calls).toEqual([
      [{ cardId: 'x', typeId: 'order' }],
      [{ cardId: 'x', typeId: undefined }],
    ]);
  });

  it('volta ao padrão o card de um tipo que saiu do catálogo', () => {
    renderField({ id: 'x', title: 'Notebooks', typeId: 'gone' });

    const field = screen.getByLabelText('Tipo') as HTMLSelectElement;
    expect(field.value).toBe('');
  });

  it('diz onde criar os tipos quando o quadro não tem nenhum', () => {
    renderField({ id: 'x', title: 'Notebooks' }, false);

    expect(screen.getByText(/Crie os tipos do quadro/)).toBeTruthy();
  });
});
