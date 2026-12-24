import { fireEvent, render, screen } from '@testing-library/react';

import { BlockCatalogSearch } from './block-catalog-search';

describe('BlockCatalogSearch', () => {
  it('devolve o texto digitado no campo "Buscar bloco"', () => {
    const onChange = vi.fn();
    render(<BlockCatalogSearch query="" matchCount={20} onChange={onChange} />);

    fireEvent.change(screen.getByRole('searchbox', { name: 'Buscar bloco' }), {
      target: { value: 'timer' },
    });

    expect(onChange).toHaveBeenCalledWith('timer');
  });

  it('avisa só quando há texto e nenhum bloco casa com ele', () => {
    const { rerender } = render(
      <BlockCatalogSearch query="  " matchCount={0} onChange={vi.fn()} />,
    );
    expect(screen.getByRole('status').textContent).toBe('');

    rerender(
      <BlockCatalogSearch query="zzz" matchCount={0} onChange={vi.fn()} />,
    );
    expect(screen.getByRole('status').textContent).toBe(
      'Nenhum bloco encontrado.',
    );

    rerender(
      <BlockCatalogSearch query="timer" matchCount={1} onChange={vi.fn()} />,
    );
    expect(screen.getByRole('status').textContent).toBe('');
  });
});
