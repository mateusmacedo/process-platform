import { fireEvent, render, screen, within } from '@testing-library/react';

import { BlockCatalogProvider } from './block-catalog-context';
import { BlockPicker, compatibleSpecs } from './block-picker';
import { specOf } from './model/block-specs';

describe('compatibleSpecs', () => {
  it('no meio da conexão, só blocos com entrada e saída', () => {
    const kinds = compatibleSpecs({ purpose: 'edge', edgeId: 'e' }).map(
      (spec) => spec.kind,
    );

    expect(kinds).toContain('human-task');
    expect(kinds).not.toContain('end');
    expect(kinds).not.toContain('start');
    expect(kinds).not.toContain('exception');
  });

  it('a partir de uma saída, qualquer bloco com entrada, inclusive o Fim', () => {
    const kinds = compatibleSpecs({
      purpose: 'output',
      source: 's',
      sourceHandle: 'out',
      position: { x: 0, y: 0 },
    }).map((spec) => spec.kind);

    expect(kinds).toContain('end');
    expect(kinds).not.toContain('annotation');
  });
});

describe('compatibleSpecs com os blocos do serviço', () => {
  it('filtra pelos limites que o serviço informa', () => {
    const specs = [
      { ...specOf('task'), input: 'none' as const },
      specOf('timer'),
      { ...specOf('end'), output: 'none' as const },
    ];

    const kinds = compatibleSpecs({ purpose: 'edge', edgeId: 'e' }, specs).map(
      (spec) => spec.kind,
    );

    expect(kinds).toEqual(['timer']);
  });
});

describe('BlockPicker', () => {
  it('lista os tipos por grupo e devolve o escolhido', async () => {
    const onPick = vi.fn();
    render(
      <BlockPicker
        request={{ purpose: 'edge', edgeId: 'e' }}
        onPick={onPick}
        onCancel={vi.fn()}
      />,
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Inserir bloco na conexão',
    });

    fireEvent.click(
      within(dialog).getByRole('button', { name: /Temporizador/ }),
    );

    expect(onPick).toHaveBeenCalledWith('timer');
    expect(
      within(dialog).getByRole('region', { name: 'Desvios' }),
    ).toBeTruthy();
  });

  it('não abre sem pedido', () => {
    render(<BlockPicker request={null} onPick={vi.fn()} onCancel={vi.fn()} />);

    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('oferece só os blocos que o serviço devolveu', async () => {
    render(
      <BlockCatalogProvider
        value={{ kind: 'ready', specs: [specOf('task'), specOf('timer')] }}
      >
        <BlockPicker
          request={{ purpose: 'edge', edgeId: 'e' }}
          onPick={vi.fn()}
          onCancel={vi.fn()}
        />
      </BlockCatalogProvider>,
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Inserir bloco na conexão',
    });

    expect(
      within(dialog).getAllByRole('button', { name: /^(Etapa|Temporizador)/ }),
    ).toHaveLength(2);
    expect(
      within(dialog).queryByRole('region', { name: 'Desvios' }),
    ).toBeNull();
  });

  it('avisa a leitura do catálogo e a falha dela', async () => {
    const { rerender } = render(
      <BlockCatalogProvider value={{ kind: 'loading' }}>
        <BlockPicker
          request={{ purpose: 'edge', edgeId: 'e' }}
          onPick={vi.fn()}
          onCancel={vi.fn()}
        />
      </BlockCatalogProvider>,
    );
    expect(await screen.findByText('Carregando os blocos…')).toBeTruthy();

    rerender(
      <BlockCatalogProvider
        value={{ kind: 'failed', message: 'Sem rede.', retry: vi.fn() }}
      >
        <BlockPicker
          request={{ purpose: 'edge', edgeId: 'e' }}
          onPick={vi.fn()}
          onCancel={vi.fn()}
        />
      </BlockCatalogProvider>,
    );

    expect(
      screen.getByText('Não foi possível carregar os blocos. Sem rede.'),
    ).toBeTruthy();
  });
});
