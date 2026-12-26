import { fireEvent, render, screen, within } from '@testing-library/react';

import type { BlockCatalog } from './block-catalog';
import { BlockCatalogProvider } from './block-catalog-context';
import { SERVICE_BLOCK_CATALOG } from './block-catalog-test-kit';
import { BLOCK_DRAG_TYPE, BlockPalette } from './block-palette';
import { notationCaption, notationOf } from './model/block-notation';
import { BLOCK_SPECS, specOf } from './model/block-specs';

function renderWith(catalog: BlockCatalog, onAdd = vi.fn()) {
  render(
    <BlockCatalogProvider value={catalog}>
      <BlockPalette onAdd={onAdd} />
    </BlockCatalogProvider>,
  );
  return onAdd;
}

function searchBox() {
  return screen.getByRole('searchbox', { name: 'Buscar bloco' });
}

function searchFor(query: string) {
  fireEvent.change(searchBox(), { target: { value: query } });
}

function insertNames() {
  return screen
    .queryAllByRole('button', { name: /^Inserir / })
    .map((button) => button.getAttribute('aria-label'));
}

function itemOf(label: string) {
  const insert = screen.getByRole('button', { name: `Inserir ${label}` });
  return insert.closest('li') as HTMLElement;
}

describe('BlockPalette', () => {
  it('lista os vinte e cinco blocos e insere pelo botão', () => {
    const onAdd = vi.fn();
    render(<BlockPalette onAdd={onAdd} />);

    expect(screen.getAllByRole('listitem')).toHaveLength(25);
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

  it('insere e arrasta o Fim com término que o serviço aceita', () => {
    const onAdd = renderWith(SERVICE_BLOCK_CATALOG);
    const dataTransfer = { setData: vi.fn(), effectAllowed: 'none' };

    fireEvent.dragStart(itemOf('Fim com término'), { dataTransfer });
    fireEvent.click(
      screen.getByRole('button', { name: 'Inserir Fim com término' }),
    );

    expect(dataTransfer.setData).toHaveBeenCalledWith(
      BLOCK_DRAG_TYPE,
      'terminate-end',
    );
    expect(onAdd).toHaveBeenCalledWith('terminate-end');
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

  it('mostra o símbolo decorativo e o nome em BPMN em cada item', () => {
    render(<BlockPalette onAdd={vi.fn()} />);

    for (const spec of BLOCK_SPECS) {
      const item = itemOf(spec.label);
      const symbol = item.querySelector('.process-symbol');
      const caption = notationCaption(notationOf(spec.kind));
      expect(symbol?.getAttribute('aria-hidden')).toBe('true');
      expect(within(item).getByText(caption)).toBeTruthy();
    }
    expect(
      within(itemOf('Temporizador')).getByText(
        'BPMN: Evento intermediário de timer',
      ),
    ).toBeTruthy();
    expect(
      within(itemOf('Aprovação')).getByText(
        'Próprio da plataforma; no BPMN, o mais próximo é Tarefa de usuário',
      ),
    ).toBeTruthy();
  });

  it('busca pelo nome sem distinguir acento nem maiúscula', () => {
    render(<BlockPalette onAdd={vi.fn()} />);

    searchFor('CONVERGENCIA');

    expect(insertNames()).toEqual(['Inserir Convergência de alternativas']);
    expect(screen.getByRole('list', { name: 'Desvios' })).toBeTruthy();
    expect(screen.queryByRole('list', { name: 'Atividades' })).toBeNull();
  });

  it('busca pelo termo que quem conhece BPMN usa', () => {
    render(<BlockPalette onAdd={vi.fn()} />);

    searchFor('gateway');

    expect(insertNames()).toEqual([
      'Inserir Decisão exclusiva',
      'Inserir Decisão por evento',
      'Inserir Convergência de alternativas',
      'Inserir Decisão inclusiva',
      'Inserir Junção inclusiva',
      'Inserir Abertura paralela',
      'Inserir Sincronização paralela',
    ]);
  });

  it('avisa que não achou bloco e não mostra grupo nenhum', () => {
    render(<BlockPalette onAdd={vi.fn()} />);

    searchFor('zzz');

    expect(screen.getByRole('status').textContent).toBe(
      'Nenhum bloco encontrado.',
    );
    expect(screen.queryByRole('list')).toBeNull();
    expect(screen.queryByRole('heading', { level: 3 })).toBeNull();
  });

  it('devolve todos os blocos quando a busca é limpa', () => {
    render(<BlockPalette onAdd={vi.fn()} />);
    searchFor('zzz');

    searchFor('');

    expect(screen.getAllByRole('listitem')).toHaveLength(BLOCK_SPECS.length);
    expect(screen.getByRole('status').textContent).toBe('');
  });

  it('busca só entre os blocos que o serviço devolveu', () => {
    renderWith({
      kind: 'ready',
      specs: [specOf('start'), specOf('task'), specOf('end')],
    });

    searchFor('evento');

    expect(insertNames()).toEqual(['Inserir Início', 'Inserir Fim']);
    searchFor('gateway');
    expect(insertNames()).toEqual([]);
    expect(screen.getByRole('status').textContent).toBe(
      'Nenhum bloco encontrado.',
    );
  });

  it('arrasta e insere o bloco achado pela busca', () => {
    const onAdd = vi.fn();
    render(<BlockPalette onAdd={onAdd} />);
    const dataTransfer = { setData: vi.fn(), effectAllowed: 'none' };
    searchFor('convergencia');

    fireEvent.dragStart(itemOf('Convergência de alternativas'), {
      dataTransfer,
    });
    fireEvent.click(
      screen.getByRole('button', {
        name: 'Inserir Convergência de alternativas',
      }),
    );

    expect(dataTransfer.setData).toHaveBeenCalledWith(BLOCK_DRAG_TYPE, 'merge');
    expect(onAdd).toHaveBeenCalledWith('merge');
  });

  it.each<BlockCatalog>([
    { kind: 'loading' },
    { kind: 'failed', message: 'Sem rede.', retry: vi.fn() },
  ])('não oferece a busca sem o catálogo ($kind)', (catalog) => {
    renderWith(catalog);

    expect(screen.queryByRole('searchbox')).toBeNull();
  });
});
