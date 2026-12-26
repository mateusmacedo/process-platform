import { fireEvent, screen, within } from '@testing-library/react';
import type { Graph } from '../model/blocks';
import { block, link } from '../model/test-graph';
import { amount, decision, flowWith, renderBlock } from './data-flow-test-kit';

describe('entradas e saídas do subprocesso', () => {
  const analysis = block({
    id: 'analise',
    type: 'subprocess',
    data: {
      label: 'Análise',
      dataInputs: [
        { id: 'i1', key: 'minimo', expression: 'etapas.pedido.total' },
      ],
    },
  });

  it('cria, edita e remove uma entrada', () => {
    const commands = renderBlock({
      graph: flowWith(analysis),
      nodeId: 'analise',
    });
    const inputs = screen.getByRole('group', { name: 'Dados de entrada' });

    fireEvent.click(
      within(inputs).getByRole('button', { name: 'Adicionar entrada' }),
    );
    expect(commands.addMapping).toHaveBeenCalledWith({
      nodeId: 'analise',
      list: 'dataInputs',
    });

    fireEvent.change(within(inputs).getByLabelText('Chave da entrada 1'), {
      target: { value: 'limite' },
    });
    expect(commands.updateMapping).toHaveBeenLastCalledWith({
      nodeId: 'analise',
      list: 'dataInputs',
      mappingId: 'i1',
      patch: { key: 'limite' },
    });

    fireEvent.change(
      within(inputs).getByLabelText('Expressão da entrada minimo'),
      {
        target: { value: 'etapas.pedido.valor' },
      },
    );
    expect(commands.updateMapping).toHaveBeenLastCalledWith({
      nodeId: 'analise',
      list: 'dataInputs',
      mappingId: 'i1',
      patch: { expression: 'etapas.pedido.valor' },
    });

    fireEvent.click(
      within(inputs).getByRole('button', { name: 'Remover a entrada minimo' }),
    );
    expect(commands.removeMapping).toHaveBeenCalledWith({
      nodeId: 'analise',
      list: 'dataInputs',
      mappingId: 'i1',
    });
  });

  it('mostra o problema da expressão da entrada que a validação do serviço devolveu e a lista de saídas vazia', () => {
    renderBlock({
      graph: flowWith(analysis),
      nodeId: 'analise',
      issues: [
        {
          key: 'data-input-expression:analise:i1',
          nodeId: 'analise',
          severity: 'error',
          message:
            'Análise: a entrada minimo: o bloco Pedido não tem o dado "total".',
        },
      ],
    });
    const outputs = screen.getByRole('group', { name: 'Dados de saída' });

    expect(
      screen
        .getByLabelText('Expressão da entrada minimo')
        .getAttribute('aria-invalid'),
    ).toBe('true');
    expect(
      within(outputs).getByText(
        'Nenhuma saída: os blocos seguintes não leem nada do subprocesso.',
      ),
    ).toBeTruthy();
    fireEvent.click(
      within(outputs).getByRole('button', { name: 'Adicionar saída' }),
    );
  });
});

describe('dados disponíveis', () => {
  it('lista o que os blocos anteriores oferecem e fixa as chaves ao copiar', () => {
    const commands = renderBlock({
      graph: flowWith(decision()),
      nodeId: 'decisao',
    });

    expect(screen.getByText('etapas.pedido.valor')).toBeTruthy();
    expect(screen.getByText('etapas.pedido.origem')).toBeTruthy();

    fireEvent.click(
      screen.getByRole('button', { name: 'Copiar etapas.pedido.valor' }),
    );

    expect(
      screen.getByRole('button', { name: 'Copiar etapas.pedido.valor' })
        .textContent,
    ).toBe('Copiado');
    expect(commands.updateStepField).toHaveBeenCalledWith({
      nodeId: 'pedido',
      fieldId: 'f-valor',
      patch: { key: 'valor' },
    });
  });

  it('não fixa a chave que já está escrita', () => {
    const keyed = block({
      id: 'pedido',
      type: 'human-task',
      data: {
        label: 'Pedido',
        key: 'compra',
        fields: [{ ...amount, key: 'total' }],
      },
    });
    const graph: Graph = {
      nodes: [keyed, decision()],
      edges: [link({ source: 'pedido', target: 'decisao' })],
    };
    const commands = renderBlock({ graph, nodeId: 'decisao' });

    fireEvent.click(
      screen.getByRole('button', { name: 'Copiar etapas.compra.total' }),
    );

    expect(commands.updateBlock).not.toHaveBeenCalled();
    expect(commands.updateStepField).not.toHaveBeenCalled();
  });

  it('dentro de um subprocesso, lista as entradas que o dono declara', () => {
    const owner = block({
      id: 'dono',
      type: 'subprocess',
      data: { dataInputs: [{ id: 'i1', key: 'minimo', expression: 'true' }] },
    });

    renderBlock({ graph: flowWith(decision()), nodeId: 'decisao', owner });

    expect(screen.getByText('entrada.minimo')).toBeTruthy();
    fireEvent.click(
      screen.getByRole('button', { name: 'Copiar entrada.minimo' }),
    );
  });

  it('no canvas do processo, oferece as entradas que os blocos já leem da chamada', () => {
    const graph = flowWith(decision('entrada.minimo > 3'));

    renderBlock({ graph, nodeId: 'decisao' });

    expect(screen.getByText('Entradas da chamada')).toBeTruthy();
    expect(
      screen.getByRole('button', { name: 'Copiar entrada.minimo' }),
    ).toBeTruthy();
    expect(screen.getByText(/Quando outro processo chama este/)).toBeTruthy();
  });

  it('avisa quando nada está disponível', () => {
    const alone: Graph = { nodes: [decision()], edges: [] };

    renderBlock({ graph: alone, nodeId: 'decisao' });

    expect(
      screen.getByText(
        /Nenhum bloco anterior oferece dados\. Um bloco oferece/,
      ),
    ).toBeTruthy();
  });
});
