import { fireEvent, render, screen } from '@testing-library/react';

import type { BlockCatalog } from './block-catalog';
import { BlockCatalogProvider } from './block-catalog-context';
import { BLOCK_DRAG_TYPE, BlockPalette } from './block-palette';
import { BLOCK_SPECS, specOf } from './model/block-specs';

function renderWith(catalog: BlockCatalog, onAdd = vi.fn()) {
  render(
    <BlockCatalogProvider value={catalog}>
      <BlockPalette onAdd={onAdd} />
    </BlockCatalogProvider>,
  );
  return onAdd;
}

describe('BlockPalette', () => {
  it('lista os vinte blocos e insere pelo botão', () => {
    const onAdd = vi.fn();
    render(<BlockPalette onAdd={onAdd} />);

    expect(screen.getAllByRole('listitem')).toHaveLength(20);
    expect(screen.getByRole('button', { name: 'Inserir Laço' })).toBeTruthy();
    fireEvent.click(
      screen.getByRole('button', { name: 'Inserir Decisão exclusiva' }),
    );

    expect(onAdd).toHaveBeenCalledWith('decision');
  });

  it('oferece a Aprovação entre as atividades', () => {
    const onAdd = vi.fn();
    render(<BlockPalette onAdd={onAdd} />);

    fireEvent.click(screen.getByRole('button', { name: 'Inserir Aprovação' }));

    expect(onAdd).toHaveBeenCalledWith('approval');
  });

  it('leva o tipo do bloco no arraste', () => {
    render(<BlockPalette onAdd={vi.fn()} />);
    const dataTransfer = { setData: vi.fn(), effectAllowed: 'none' };

    fireEvent.dragStart(
      screen
        .getByText('Convergência de alternativas')
        .closest('li') as HTMLElement,
      { dataTransfer },
    );

    expect(dataTransfer.setData).toHaveBeenCalledWith(BLOCK_DRAG_TYPE, 'merge');
    expect(dataTransfer.effectAllowed).toBe('copy');
  });

  it('oferece só os blocos que o serviço devolveu, agrupados pelas categorias do painel', () => {
    const onAdd = renderWith({
      kind: 'ready',
      specs: [specOf('start'), specOf('task'), specOf('end')],
    });

    expect(screen.getAllByRole('listitem')).toHaveLength(3);
    expect(screen.queryByText('Decisão exclusiva')).toBeNull();
    expect(screen.queryByRole('list', { name: 'Desvios' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: 'Inserir Início' }));

    expect(onAdd).toHaveBeenCalledWith('start');
  });

  it('avisa que os blocos estão carregando, sem oferecer nenhum', () => {
    renderWith({ kind: 'loading' });

    expect(screen.getByText('Carregando os blocos…')).toBeTruthy();
    expect(screen.queryAllByRole('listitem')).toHaveLength(0);
  });

  it('mostra a falha da leitura do catálogo e deixa tentar de novo', () => {
    const retry = vi.fn();
    renderWith({ kind: 'failed', message: 'Servidor fora do ar.', retry });

    expect(screen.getByRole('alert').textContent).toContain(
      'Não foi possível carregar os blocos. Servidor fora do ar.',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(retry).toHaveBeenCalledTimes(1);
  });

  it('oferece os blocos do painel quando não há catálogo do serviço', () => {
    render(<BlockPalette onAdd={vi.fn()} />);

    expect(screen.getAllByRole('listitem')).toHaveLength(BLOCK_SPECS.length);
  });
});
