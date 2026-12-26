import { fireEvent, render, screen } from '@testing-library/react';

import type { BlockCatalog } from '../block-catalog';
import { BlockCatalogProvider } from '../block-catalog-context';
import { SERVICE_BLOCK_CATALOG } from '../block-catalog-test-kit';
import type { BlockData, BlockKind } from '../model/blocks';
import { toProcessGraph } from '../process-graph';
import { BlockEvents } from './block-events';
import { panelCommandsMock } from './panel-commands-test-kit';

interface OpenParams {
  readonly kind: BlockKind;
  readonly data?: Partial<BlockData>;
  readonly catalog?: BlockCatalog;
}

function open({ kind, data, catalog = SERVICE_BLOCK_CATALOG }: OpenParams) {
  const graph = toProcessGraph({
    nodes: [
      {
        id: 'ev',
        type: kind,
        position: { x: 0, y: 0 },
        data: { label: 'Evento', ...data },
      },
    ],
    edges: [],
  });
  return render(
    <BlockCatalogProvider value={catalog}>
      <BlockEvents
        node={graph.nodes[0]}
        graph={graph}
        issues={[]}
        commands={panelCommandsMock()}
      />
    </BlockCatalogProvider>,
  );
}

const WITH_SIGNAL: Partial<BlockData> = {
  eventDefinitions: [{ id: 'd-1', type: 'signal' }],
};

const addButtons = () =>
  screen
    .getAllByRole('button', { name: /^(Adicionar|Encerrar)/ })
    .map((button) => button.textContent);

describe('BlockEvents', () => {
  it.each<[BlockKind, string, readonly string[]]>([
    [
      'end',
      'Resultados do fim',
      [
        'Adicionar erro',
        'Adicionar escalação',
        'Adicionar sinal',
        'Adicionar mensagem',
        'Encerrar tudo',
      ],
    ],
    [
      'throw-event',
      'Eventos lançados',
      ['Adicionar escalação', 'Adicionar sinal', 'Adicionar mensagem'],
    ],
    [
      'exception',
      'Eventos capturados',
      [
        'Adicionar erro',
        'Adicionar escalação',
        'Adicionar sinal',
        'Adicionar mensagem',
        'Adicionar tempo',
      ],
    ],
    [
      'wait-event',
      'Eventos capturados',
      ['Adicionar sinal', 'Adicionar mensagem', 'Adicionar tempo'],
    ],
    ['timer', 'Tempo da espera', ['Adicionar tempo']],
  ])('oferece em %s os tipos que o catálogo aceita', (kind, title, buttons) => {
    open({ kind });

    expect(screen.getByRole('region', { name: title })).toBeTruthy();
    expect(addButtons()).toEqual(buttons);
  });

  it('não mostra nada no bloco que não lança nem captura', () => {
    const { container } = open({ kind: 'task' });

    expect(container.textContent).toBe('');
  });

  it('avisa que os eventos do bloco estão sendo lidos', () => {
    open({ kind: 'end', data: WITH_SIGNAL, catalog: { kind: 'loading' } });

    expect(screen.getByRole('status').textContent).toBe(
      'Carregando os eventos do bloco…',
    );
  });

  it('mostra a falha do catálogo e tenta de novo', () => {
    const retry = vi.fn();
    open({
      kind: 'end',
      data: WITH_SIGNAL,
      catalog: { kind: 'failed', message: 'O servidor não respondeu.', retry },
    });

    expect(screen.getByRole('alert').textContent).toContain(
      'Não foi possível carregar os eventos do bloco.O servidor não respondeu.',
    );
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(retry).toHaveBeenCalledOnce();
  });

  it('não avisa da leitura no bloco sem eventos', () => {
    const { container } = open({
      kind: 'end',
      catalog: { kind: 'loading' },
    });

    expect(container.textContent).toBe('');
  });
});
