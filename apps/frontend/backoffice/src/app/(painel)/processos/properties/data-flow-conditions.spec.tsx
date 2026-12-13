import { fireEvent, screen, within } from '@testing-library/react';
import type { Graph } from '../model/blocks';
import { block } from '../model/test-graph';
import { decision, flowWith, renderBlock } from './data-flow-test-kit';

describe('decisão automática', () => {
  it('liga e desliga a decisão pelas condições', () => {
    const manual = block({
      id: 'decisao',
      type: 'decision',
      data: { branches: [{ id: 'a', label: 'A' }] },
    });
    const commands = renderBlock({
      graph: flowWith(manual),
      nodeId: 'decisao',
    });
    const box = screen.getByRole('checkbox', {
      name: 'Decidir sozinho pelas condições',
    });

    fireEvent.click(box);

    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'decisao',
      patch: { automatic: true },
    });
  });

  it('desliga a decisão automática ao desmarcar a caixa', () => {
    const commands = renderBlock({
      graph: flowWith(decision()),
      nodeId: 'decisao',
    });

    fireEvent.click(
      screen.getByRole('checkbox', { name: 'Decidir sozinho pelas condições' }),
    );

    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'decisao',
      patch: { automatic: undefined },
    });
  });

  it('mostra junto da condição o problema que a validação do serviço devolveu', () => {
    renderBlock({
      graph: flowWith(decision('etapas.pedido.total > 1')),
      nodeId: 'decisao',
      issues: [
        {
          key: 'rule-condition:decisao:alto',
          nodeId: 'decisao',
          branchId: 'alto',
          severity: 'error',
          message:
            'Valor alto?: a condição do ramo Alto: o bloco Pedido não tem o dado "total".',
        },
      ],
    });

    const input = screen.getByLabelText('Condição do ramo Alto');

    expect(input.getAttribute('aria-invalid')).toBe('true');
    expect(
      screen.getAllByText(
        'Valor alto?: a condição do ramo Alto: o bloco Pedido não tem o dado "total".',
      ).length,
    ).toBeGreaterThan(0);
  });

  it('monta a condição pelo dado, a comparação e o valor, e fixa as chaves citadas', () => {
    const commands = renderBlock({
      graph: flowWith(decision()),
      nodeId: 'decisao',
    });

    fireEvent.change(screen.getByLabelText('Dado da condição do ramo Alto'), {
      target: { value: 'pedido.valor' },
    });
    fireEvent.change(
      screen.getByLabelText('Comparação da condição do ramo Alto'),
      { target: { value: '>' } },
    );
    fireEvent.change(screen.getByLabelText('Valor da condição do ramo Alto'), {
      target: { value: '1000' },
    });

    expect(commands.updateBranch).toHaveBeenLastCalledWith({
      nodeId: 'decisao',
      branchId: 'alto',
      patch: { condition: 'etapas.pedido.valor > 1000' },
    });
    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'pedido',
      patch: { key: 'pedido' },
    });
    expect(commands.updateStepField).toHaveBeenCalledWith({
      nodeId: 'pedido',
      fieldId: 'f-valor',
      patch: { key: 'valor' },
    });
  });

  it('mostra no construtor a condição simples já escrita', () => {
    renderBlock({
      graph: flowWith(decision('etapas.pedido.origem == "Site"')),
      nodeId: 'decisao',
    });

    const data = screen.getByLabelText('Dado da condição do ramo Alto');
    const value = screen.getByLabelText('Valor da condição do ramo Alto');

    expect(data).toHaveProperty('value', 'pedido.origem');
    expect(value).toHaveProperty('value', 'Site');
    expect(within(value).getAllByRole('option')).toHaveLength(3);
  });

  it('não oferece a lista de valores na condição simples, que compara um valor só', () => {
    const withList = block({
      id: 'pedido',
      type: 'human-task',
      data: {
        label: 'Pedido',
        fields: [
          {
            id: 'f-itens',
            label: 'Itens',
            type: 'list',
            itemType: 'text',
            required: false,
          },
          {
            id: 'f-valor',
            label: 'Valor',
            type: 'number',
            required: true,
          },
        ],
      },
    });
    const graph = flowWith(decision());
    renderBlock({
      graph: {
        ...graph,
        nodes: graph.nodes.map((node) =>
          node.id === 'pedido' ? withList : node,
        ),
      },
      nodeId: 'decisao',
    });

    const data = screen.getByLabelText('Dado da condição do ramo Alto');
    const offered = within(data)
      .getAllByRole('option')
      .map((option) => option.textContent);

    expect(offered).toContain('Pedido: Valor');
    expect(offered).not.toContain('Pedido: Itens');
  });

  it('escreve a caixa de marcação como marcada assim que o dado é escolhido', () => {
    const commands = renderBlock({
      graph: flowWith(decision()),
      nodeId: 'decisao',
    });

    fireEvent.change(screen.getByLabelText('Dado da condição do ramo Alto'), {
      target: { value: 'pedido.urgente' },
    });

    expect(commands.updateBranch).toHaveBeenLastCalledWith({
      nodeId: 'decisao',
      branchId: 'alto',
      patch: { condition: 'etapas.pedido.urgente == true' },
    });
  });

  it('na decisão manual, a condição continua um texto livre, sem construtor', () => {
    const manual = block({
      id: 'decisao',
      type: 'decision',
      data: {
        branches: [{ id: 'a', label: 'A', condition: 'acima do limite' }],
      },
    });

    renderBlock({ graph: flowWith(manual), nodeId: 'decisao' });

    expect(screen.getByLabelText('Condição do ramo A')).toHaveProperty(
      'value',
      'acima do limite',
    );
    expect(screen.queryByLabelText('Dado da condição do ramo A')).toBeNull();
  });

  it('avisa quando nenhum bloco anterior oferece dados para a condição', () => {
    const alone: Graph = { nodes: [decision()], edges: [] };

    renderBlock({ graph: alone, nodeId: 'decisao' });

    expect(
      screen.getByText(
        'Nenhum bloco anterior oferece dados para montar a condição.',
      ),
    ).toBeTruthy();
  });
});
