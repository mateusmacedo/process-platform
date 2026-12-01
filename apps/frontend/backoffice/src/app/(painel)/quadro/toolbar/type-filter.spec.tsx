import { fireEvent, render, screen } from '@testing-library/react';

import { TypeFilter, type TypeFilterProps } from './type-filter';

function renderFilter(selected: ReadonlySet<string> = new Set()) {
  const props: TypeFilterProps = {
    types: [{ id: 'order', name: 'Pedido', color: 'primary' }],
    selected,
    onToggle: vi.fn(),
    onClear: vi.fn(),
    onManage: vi.fn(),
  };
  render(<TypeFilter {...props} />);
  fireEvent.click(screen.getByRole('button', { name: /Tipos/ }));
  return props;
}

describe('TypeFilter', () => {
  it('oferece o tipo padrão e os do quadro e marca o escolhido', () => {
    const props = renderFilter();

    fireEvent.click(screen.getByLabelText('Cartão'));
    fireEvent.click(screen.getByLabelText('Pedido'));

    expect(props.onToggle).toHaveBeenNthCalledWith(1, '');
    expect(props.onToggle).toHaveBeenNthCalledWith(2, 'order');
    expect(
      (
        screen.getByRole('button', {
          name: 'Limpar filtro',
        }) as HTMLButtonElement
      ).disabled,
    ).toBe(true);
  });

  it('mostra quantos tipos estão no filtro, limpa e leva ao catálogo', () => {
    const props = renderFilter(new Set(['order']));

    expect(screen.getByText('no filtro')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Limpar filtro' }));
    fireEvent.click(screen.getByRole('button', { name: 'Gerenciar tipos' }));

    expect(props.onClear).toHaveBeenCalled();
    expect(props.onManage).toHaveBeenCalled();
  });
});
