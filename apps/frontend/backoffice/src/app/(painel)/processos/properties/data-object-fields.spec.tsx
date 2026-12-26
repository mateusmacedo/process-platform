import { fireEvent, render, screen, within } from '@testing-library/react';

import { DeclarationsProvider } from '../declarations-context';
import type { BlockData, Graph } from '../model/blocks';
import { EMPTY_DECLARATIONS } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import { block, link } from '../model/test-graph';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { BlockProperties } from './block-properties';
import { panelCommandsMock } from './panel-commands-test-kit';

const ITEM = 'Item de dados';
const READS = 'Etapas que leem';
const WRITES = 'Etapas que gravam';

interface OpenParams {
  readonly data?: Partial<BlockData>;
  readonly issues?: readonly ProcessIssue[];
}

/** O painel do objeto "Pedido", que Conferir grava e Pagar lê. */
function openObject({ data, issues = [] }: OpenParams = {}) {
  const graph: Graph = {
    nodes: [
      block({
        id: 'order',
        type: 'data-object',
        data: { label: 'Pedido', ...data },
      }),
      block({ id: 'check', type: 'task', data: { label: 'Conferir' } }),
      block({ id: 'pay', type: 'task', data: { label: 'Pagar' } }),
      block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
    ],
    edges: [
      link({ source: 'check', target: 'order' }),
      link({ source: 'order', target: 'pay' }),
    ],
  };
  const processGraph = toProcessGraph(graph);
  const commands = panelCommandsMock();
  render(
    <DeclarationsProvider
      value={{
        ...EMPTY_DECLARATIONS,
        itemDefinitions: [
          { id: 'pedido' },
          { id: 'recibo' },
          { id: 'recibos', collection: true },
        ],
      }}
    >
      <BlockProperties
        node={processGraph.nodes[0] as ProcessNode}
        graph={processGraph}
        lanes={[]}
        issues={issues}
        commands={commands}
      />
    </DeclarationsProvider>,
  );
  return commands;
}

function optionsOf(select: HTMLElement) {
  return within(select)
    .getAllByRole('option')
    .map((option) => option.textContent);
}

describe('propriedades do objeto de dados', () => {
  it('muda o título, a descrição e a marca de lista', () => {
    const commands = openObject();

    fireEvent.change(screen.getByLabelText('Título'), {
      target: { value: 'Compra' },
    });
    fireEvent.change(screen.getByLabelText('Descrição'), {
      target: { value: 'O que o cliente pediu.' },
    });
    fireEvent.click(screen.getByLabelText('É uma lista'));

    expect(commands.updateBlock.mock.calls.map(([change]) => change)).toEqual([
      { nodeId: 'order', patch: { label: 'Compra' } },
      { nodeId: 'order', patch: { description: 'O que o cliente pediu.' } },
      { nodeId: 'order', patch: { collection: true } },
    ]);
  });

  it('desmarca a lista sem deixar o campo no desenho', () => {
    const commands = openObject({ data: { collection: true } });

    fireEvent.click(screen.getByLabelText('É uma lista'));

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'order',
      patch: { collection: undefined },
    });
  });

  it('com um item escolhido, só mostra a marca de lista, que é a do item', () => {
    openObject({ data: { itemRef: 'recibos' } });
    const mark = screen.getByRole('checkbox', { name: 'É uma lista' });

    expect(mark).toHaveProperty('checked', true);
    expect(mark).toHaveProperty('disabled', true);
    expect(
      screen.getByText(/^Quem diz se é uma lista é o item "recibos"/),
    ).toBeTruthy();
  });

  it('escolher o item tira a marca que o objeto tinha', () => {
    const commands = openObject({ data: { collection: true } });

    fireEvent.change(screen.getByLabelText(ITEM), {
      target: { value: 'pedido' },
    });

    expect(commands.updateBlock.mock.calls).toStrictEqual([
      [
        {
          nodeId: 'order',
          patch: { itemRef: 'pedido', collection: undefined },
        },
      ],
    ]);
  });

  it('escolhe o item de dados e o tira', () => {
    const commands = openObject({ data: { itemRef: 'pedido' } });
    const select = screen.getByLabelText(ITEM);

    expect(optionsOf(select)).toEqual([
      'Nenhum',
      'pedido',
      'recibo',
      'recibos',
    ]);
    fireEvent.change(select, { target: { value: 'recibo' } });
    fireEvent.change(select, { target: { value: '' } });

    expect(commands.updateBlock.mock.calls.map(([change]) => change)).toEqual([
      { nodeId: 'order', patch: { itemRef: 'recibo' } },
      { nodeId: 'order', patch: { itemRef: undefined } },
    ]);
  });

  it('mantém à vista o item que não existe mais, com o problema da validação', () => {
    const message = 'Pedido: o item de dados escolhido não existe mais.';
    openObject({
      data: { itemRef: 'antigo' },
      issues: [
        {
          key: 'unknown-data-item:order',
          severity: 'error',
          nodeId: 'order',
          message,
        },
      ],
    });
    const select = screen.getByLabelText(ITEM);

    expect(select).toHaveProperty('value', 'antigo');
    expect(optionsOf(select)).toContain('antigo (inválido)');
    expect(select.closest('div')?.textContent).toContain(message);
  });

  it('diz que o objeto só documenta o processo', () => {
    openObject();

    expect(screen.getByText(/Só documenta o processo/)).toBeTruthy();
  });
});

describe('quem lê e quem grava o objeto', () => {
  it('lista as etapas ligadas e só oferece as que ainda podem ser', () => {
    openObject();
    const reads = screen.getByRole('group', { name: READS });
    const writes = screen.getByRole('group', { name: WRITES });

    expect(within(reads).getByRole('listitem').textContent).toBe('Pagar');
    expect(within(writes).getByRole('listitem').textContent).toBe('Conferir');
    expect(optionsOf(within(reads).getByRole('combobox'))).toEqual([
      'Adicionar etapa que lê',
      'Conferir',
      'Fim',
    ]);
    expect(optionsOf(within(writes).getByRole('combobox'))).toEqual([
      'Adicionar etapa que grava',
      'Pagar',
    ]);
  });

  it('liga a etapa escolhida e desliga a que está na lista', () => {
    const commands = openObject();
    const reads = screen.getByRole('group', { name: READS });

    fireEvent.change(within(reads).getByRole('combobox'), {
      target: { value: 'end' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'Desligar Conferir' }));

    expect(commands.linkData).toHaveBeenCalledWith({
      objectId: 'order',
      stepId: 'end',
      use: 'read',
    });
    expect(commands.unlinkData).toHaveBeenCalledWith('check-out-order');
  });
});
