import { fireEvent, render, screen } from '@testing-library/react';

import { ProcessDataList } from './process-data-list';

describe('ProcessDataList', () => {
  it('não mostra nada enquanto nenhuma etapa deixou dado', () => {
    const { container } = render(
      <ProcessDataList steps={[]} workspaceId="w-1" />,
    );

    expect(container.textContent).toBe('');
  });

  it('conta uma etapa só no singular, abre e fecha a lista pelo botão', () => {
    render(
      <ProcessDataList
        workspaceId="w-1"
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
    fireEvent.click(toggle);
    expect(
      screen.getByRole('list', { name: 'Dados do processo' }),
    ).toBeTruthy();
    expect(screen.getByText('1500')).toBeTruthy();
    fireEvent.click(toggle);
    expect(
      screen.queryByRole('list', { name: 'Dados do processo' }),
    ).toBeNull();
  });

  it('mostra o aviso junto do valor que ficou sem a conferência', () => {
    render(
      <ProcessDataList
        workspaceId="w-1"
        steps={[
          {
            stepRef: 'pedido',
            name: 'Pedido',
            entries: [
              { label: 'CNPJ', value: '111', mark: 'Não conferido na API' },
              { label: 'Nome', value: 'Ana' },
            ],
          },
        ]}
      />,
    );
    fireEvent.click(screen.getByRole('button', { name: /^Dados do processo/ }));

    const values = screen.getAllByRole('definition');
    expect(values.map((value) => value.textContent)).toEqual([
      '111Não conferido na API',
      'Ana',
    ]);
  });
});
