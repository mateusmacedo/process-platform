import { fireEvent, render, screen, within } from '@testing-library/react';

import { RunDataList } from './run-data-list';

describe('RunDataList', () => {
  it('não mostra nada enquanto nenhuma etapa produziu dado', () => {
    const { container } = render(<RunDataList steps={[]} />);

    expect(container.textContent).toBe('');
  });

  it('lista os dados de cada etapa, com o nome dela', () => {
    render(
      <RunDataList
        open
        steps={[
          {
            stepRef: 'pedido',
            name: 'Pedido',
            entries: [
              { label: 'Valor', value: '1500' },
              { label: 'Urgente', value: 'Sim' },
            ],
          },
          {
            stepRef: 'analise',
            name: 'Análise',
            entries: [{ label: 'Caminho seguido', value: 'Aprovado' }],
          },
        ]}
      />,
    );

    const toggle = screen.getByRole('button', {
      name: 'Dados do processo (2 etapas)',
    });
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    const order = screen.getByText('Pedido').closest('li');
    if (order === null) {
      throw new Error('A etapa Pedido não está numa linha da lista.');
    }
    expect(within(order).getByText('Valor')).toBeTruthy();
    expect(within(order).getByText('1500')).toBeTruthy();
    expect(screen.getByText('Aprovado')).toBeTruthy();
  });

  it('conta uma etapa só no singular e abre a lista ao acionar o botão', () => {
    render(
      <RunDataList
        steps={[
          {
            stepRef: 'pedido',
            name: 'Pedido',
            entries: [{ label: 'Valor', value: '1500' }],
          },
        ]}
      />,
    );

    const toggle = screen.getByRole('button', {
      name: 'Dados do processo (1 etapa)',
    });
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(screen.queryByText('1500')).toBeNull();

    fireEvent.click(toggle);

    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    expect(screen.getByText('1500')).toBeTruthy();
  });
});
