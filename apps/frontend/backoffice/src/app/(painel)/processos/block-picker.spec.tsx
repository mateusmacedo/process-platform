import { fireEvent, render, screen, within } from '@testing-library/react';

import { BlockCatalogProvider } from './block-catalog-context';
import {
  BlockPicker,
  compatibleSpecs,
  linkableSpecs,
  type PickerRequest,
} from './block-picker';
import { BLOCK_SPECS, specOf } from './model/block-specs';
import type { Graph } from './model/blocks';
import { block, link } from './model/test-graph';

const GRAPH: Graph = {
  nodes: [
    block({ id: 's', type: 'event-gateway' }),
    block({ id: 'espera', type: 'wait-event' }),
    block({ id: 'etapa', type: 'task' }),
    block({ id: 'fim', type: 'end' }),
  ],
  edges: [
    link({ source: 's', target: 'espera' }),
    link({ source: 'etapa', target: 'fim' }),
  ],
};

const EMPTY_GRAPH: Graph = { nodes: [], edges: [] };

const EDGE_REQUEST: PickerRequest = { purpose: 'edge', edgeId: 'e' };

const OUTPUT_REQUEST: PickerRequest = {
  purpose: 'output',
  source: 's',
  sourceHandle: 'out',
  position: { x: 0, y: 0 },
};

interface PickerProps {
  readonly request: PickerRequest | null;
  readonly onPick?: () => void;
}

function picker({ request, onPick = vi.fn() }: Readonly<PickerProps>) {
  return (
    <BlockPicker
      graph={EMPTY_GRAPH}
      request={request}
      onPick={onPick}
      onCancel={vi.fn()}
    />
  );
}

function findPicker() {
  return screen.findByRole('dialog');
}

function searchBox(dialog: HTMLElement) {
  return within(dialog).getByRole('searchbox', { name: 'Buscar bloco' });
}

interface SearchForParams {
  readonly dialog: HTMLElement;
  readonly query: string;
}

function searchFor({ dialog, query }: Readonly<SearchForParams>) {
  fireEvent.change(searchBox(dialog), { target: { value: query } });
}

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
    expect(kinds).not.toContain('data-object');
  });
});

describe('linkableSpecs', () => {
  function kindsFor(request: PickerRequest) {
    return linkableSpecs({ request, specs: BLOCK_SPECS, graph: GRAPH }).map(
      (spec) => spec.kind,
    );
  }

  it('da Decisão por evento, só oferece quem espera um evento', () => {
    expect(kindsFor(OUTPUT_REQUEST)).toEqual([
      'wait-event',
      'timer',
      'receive-task',
    ]);
    expect(kindsFor({ purpose: 'edge', edgeId: 's-out-espera' })).toEqual([
      'wait-event',
      'timer',
      'receive-task',
    ]);
  });

  it('não oferece a Decisão por evento antes de um bloco que não espera nada', () => {
    const kinds = kindsFor({ purpose: 'edge', edgeId: 'etapa-out-fim' });

    expect(kinds).toContain('decision');
    expect(kinds).not.toContain('event-gateway');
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
        graph={EMPTY_GRAPH}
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
    render(
      <BlockPicker
        graph={EMPTY_GRAPH}
        request={null}
        onPick={vi.fn()}
        onCancel={vi.fn()}
      />,
    );

    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('oferece só os blocos que o serviço devolveu', async () => {
    render(
      <BlockCatalogProvider
        value={{ kind: 'ready', specs: [specOf('task'), specOf('timer')] }}
      >
        <BlockPicker
          graph={EMPTY_GRAPH}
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
          graph={EMPTY_GRAPH}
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
          graph={EMPTY_GRAPH}
          request={{ purpose: 'edge', edgeId: 'e' }}
          onPick={vi.fn()}
          onCancel={vi.fn()}
        />
      </BlockCatalogProvider>,
    );

    expect(
      screen.getByText('Não foi possível carregar os blocos. Sem rede.'),
    ).toBeTruthy();
    expect(screen.queryByRole('searchbox')).toBeNull();
  });

  it('põe o símbolo e o nome em BPMN em cada opção, sem mudar o nome do botão', async () => {
    render(picker({ request: EDGE_REQUEST }));
    const dialog = await findPicker();

    const option = within(dialog).getByRole('button', {
      name: `Temporizador ${specOf('timer').hint}`,
      description: 'BPMN: Evento intermediário de timer',
    });

    const symbol = option.querySelector('.process-symbol');
    expect(symbol?.getAttribute('aria-hidden')).toBe('true');
    expect(
      within(dialog).getByRole('button', {
        name: /^Aprovação/,
        description:
          'Próprio da plataforma; no BPMN, o mais próximo é Tarefa de usuário',
      }),
    ).toBeTruthy();
  });

  it('explica a barra do caminho padrão na legenda das conexões', async () => {
    render(picker({ request: EDGE_REQUEST }));
    const dialog = await findPicker();

    const legend = within(dialog).getByRole('list', {
      name: 'Legenda das conexões',
    });

    expect(within(legend).getByText('Caminho padrão')).toBeTruthy();
    expect(legend.querySelector('.process-flow-mark--default')).toBeTruthy();
  });

  it('explica a etiqueta da conexão com problema na legenda das conexões', async () => {
    render(picker({ request: EDGE_REQUEST }));
    const dialog = await findPicker();

    const legend = within(dialog).getByRole('list', {
      name: 'Legenda das conexões',
    });
    const item = within(legend).getByText('Problema').closest('li');

    expect(item?.textContent).toContain('conexão que quebra uma regra');
    expect(
      item?.querySelector('.process-flow-symbol__line--problem'),
    ).toBeTruthy();
  });

  it('soma a busca ao que cabe no pedido', async () => {
    render(picker({ request: EDGE_REQUEST }));
    const dialog = await findPicker();

    searchFor({ dialog, query: 'evento' });

    expect(
      within(dialog).getAllByRole('button', {
        name: /^(Aguardar evento|Temporizador|Decisão por evento)/,
      }),
    ).toHaveLength(3);
    expect(
      within(dialog).queryByRole('button', {
        name: /^(Início|Fim|Evento de borda)/,
      }),
    ).toBeNull();
    expect(within(dialog).getAllByRole('region')).toHaveLength(2);
  });

  it('avisa quando o bloco procurado não cabe no pedido', async () => {
    const { rerender } = render(picker({ request: EDGE_REQUEST }));
    const dialog = await findPicker();

    searchFor({ dialog, query: 'evento de fim' });

    expect(within(dialog).getByRole('status').textContent).toBe(
      'Nenhum bloco encontrado.',
    );
    expect(within(dialog).queryByRole('region')).toBeNull();

    rerender(picker({ request: OUTPUT_REQUEST }));
    searchFor({ dialog, query: 'evento de fim' });

    expect(within(dialog).getByRole('button', { name: /^Fim/ })).toBeTruthy();
  });

  it('escolhe o bloco achado pela busca', async () => {
    const onPick = vi.fn();
    render(picker({ request: EDGE_REQUEST, onPick }));
    const dialog = await findPicker();
    searchFor({ dialog, query: 'CONVERGENCIA' });

    fireEvent.click(
      within(dialog).getByRole('button', { name: /^Convergência/ }),
    );

    expect(onPick).toHaveBeenCalledWith('merge');
  });

  it('começa sem busca quando o diálogo é aberto de novo', async () => {
    const { rerender } = render(picker({ request: EDGE_REQUEST }));
    searchFor({ dialog: await findPicker(), query: 'gateway' });

    rerender(picker({ request: null }));
    rerender(picker({ request: { purpose: 'edge', edgeId: 'e' } }));
    const dialog = await findPicker();

    expect((searchBox(dialog) as HTMLInputElement).value).toBe('');
    expect(
      within(dialog).getByRole('region', { name: 'Atividades' }),
    ).toBeTruthy();
  });

  it('descarta a busca quando o pedido muda com o diálogo aberto', async () => {
    const { rerender } = render(picker({ request: EDGE_REQUEST }));
    const dialog = await findPicker();
    searchFor({ dialog, query: 'gateway' });

    rerender(picker({ request: OUTPUT_REQUEST }));

    expect((searchBox(dialog) as HTMLInputElement).value).toBe('');
    expect(
      within(dialog).getByRole('region', { name: 'Atividades' }),
    ).toBeTruthy();
  });
});
