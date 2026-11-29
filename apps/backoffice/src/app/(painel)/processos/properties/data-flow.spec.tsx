import { fireEvent, render, screen, within } from '@testing-library/react';

import type { StepField } from '@/shared/process/fields';

import type { Graph, GraphNode } from '../model/blocks';
import type { ProcessIssue } from '../model/issues';
import { block, link } from '../model/test-graph';
import { findIssues } from '../model/validation';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { BlockProperties } from './block-properties';
import type { PanelCommands } from './panel-commands';

function commandsMock() {
  return {
    updateBlock: vi.fn(),
    addBranch: vi.fn(),
    renameBranch: vi.fn(),
    updateBranch: vi.fn(),
    removeBranch: vi.fn(),
    addStepField: vi.fn(),
    updateStepField: vi.fn(),
    removeStepField: vi.fn(),
    addMapping: vi.fn(),
    updateMapping: vi.fn(),
    removeMapping: vi.fn(),
    updateEdgeLabel: vi.fn(),
    duplicateSelected: vi.fn(),
    deleteSelected: vi.fn(),
    convert: vi.fn(),
    addException: vi.fn(),
    moveToLane: vi.fn(),
    openSubprocess: vi.fn(),
    requestInsertOnEdge: vi.fn(),
    focusIssue: vi.fn(),
    focusBlock: vi.fn(),
    setDefaultBranch: vi.fn(),
  } satisfies PanelCommands;
}

const amount: StepField = {
  id: 'f-valor',
  label: 'Valor',
  type: 'number',
  required: true,
};
const origin: StepField = {
  id: 'f-origem',
  label: 'Origem',
  type: 'choice',
  required: false,
  options: ['Loja', 'Site'],
};
const urgent: StepField = {
  id: 'f-urgente',
  label: 'Urgente',
  type: 'checkbox',
  required: false,
};

const order = block({
  id: 'pedido',
  type: 'human-task',
  data: { label: 'Pedido', fields: [amount, origin, urgent] },
});

/** Canvas com o Início, o pedido e o bloco em teste, nessa ordem do fluxo. */
function flowWith(subject: GraphNode): Graph {
  return {
    nodes: [block({ id: 'start', type: 'start' }), order, subject],
    edges: [
      link({ source: 'start', target: 'pedido' }),
      link({ source: 'pedido', target: subject.id }),
    ],
  };
}

interface RenderParams {
  readonly graph: Graph;
  readonly nodeId: string;
  readonly owner?: GraphNode;
}

function renderBlock(params: RenderParams) {
  const { graph, nodeId, owner } = params;
  const processGraph = toProcessGraph(graph);
  const node = processGraph.nodes.find(
    (candidate) => candidate.id === nodeId,
  ) as ProcessNode;
  const issues: readonly ProcessIssue[] = findIssues(graph).filter(
    (issue) => issue.nodeId === nodeId,
  );
  const commands = commandsMock();
  render(
    <BlockProperties
      node={node}
      graph={processGraph}
      lanes={[]}
      issues={issues}
      commands={commands}
      owner={owner}
    />,
  );
  return commands;
}

function decision(high?: string): GraphNode {
  return block({
    id: 'decisao',
    type: 'decision',
    data: {
      label: 'Valor alto?',
      automatic: true,
      branches: [
        { id: 'alto', label: 'Alto', condition: high },
        { id: 'baixo', label: 'Baixo' },
      ],
      defaultBranchId: 'baixo',
    },
  });
}

describe('chave do bloco', () => {
  it('mostra a chave sugerida pelo título e como os blocos seguintes leem os dados', () => {
    renderBlock({ graph: flowWith(decision()), nodeId: 'pedido' });

    const input = screen.getByLabelText('Chave nas expressões');

    expect(input.getAttribute('placeholder')).toBe('pedido');
    expect(screen.getByText('etapas.pedido')).toBeTruthy();
  });

  it('grava a chave escrita', () => {
    const commands = renderBlock({
      graph: flowWith(decision()),
      nodeId: 'pedido',
    });

    fireEvent.change(screen.getByLabelText('Chave nas expressões'), {
      target: { value: 'compra' },
    });

    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'pedido',
      patch: { key: 'compra' },
    });
  });

  it('tira a chave escrita quando o campo é apagado, e a sugerida volta a valer', () => {
    const keyed = block({
      id: 'x',
      type: 'task',
      data: { label: 'Revisar', key: 'revisao' },
    });
    const commands = renderBlock({ graph: flowWith(keyed), nodeId: 'x' });

    fireEvent.change(screen.getByLabelText('Chave nas expressões'), {
      target: { value: '' },
    });

    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'x',
      patch: { key: undefined },
    });
  });

  it('explica o formato quando a chave escrita não serve', () => {
    const subject = block({
      id: 'x',
      type: 'task',
      data: { label: 'X', key: 'Minha chave' },
    });

    renderBlock({ graph: flowWith(subject), nodeId: 'x' });

    expect(
      screen.getByText(
        'Use letras minúsculas, números e "_", começando por letra.',
      ),
    ).toBeTruthy();
  });

  it('não oferece a chave no bloco de passagem', () => {
    const timer = block({ id: 't', type: 'timer' });

    renderBlock({ graph: flowWith(timer), nodeId: 't' });

    expect(screen.queryByLabelText('Chave nas expressões')).toBeNull();
  });
});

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

  it('mostra junto da condição o problema dela', () => {
    renderBlock({
      graph: flowWith(decision('etapas.pedido.total > 1')),
      nodeId: 'decisao',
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
    expect(within(value).getAllByRole('option').length).toBe(3);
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

describe('chave e valor inicial dos campos', () => {
  const total: StepField = {
    id: 'f-total',
    label: 'Total',
    type: 'number',
    required: false,
    initial: 'etapas.pedido.desconto',
  };
  const review = block({
    id: 'revisar',
    type: 'task',
    data: { label: 'Revisar', fields: [total] },
  });

  it('mostra a chave sugerida e grava a escrita e o valor inicial', () => {
    const commands = renderBlock({
      graph: flowWith(review),
      nodeId: 'revisar',
    });
    const key = screen.getByLabelText('Chave do campo Total');

    expect(key.getAttribute('placeholder')).toBe('total');
    fireEvent.change(key, { target: { value: 'soma' } });
    expect(commands.updateStepField).toHaveBeenLastCalledWith({
      nodeId: 'revisar',
      fieldId: 'f-total',
      patch: { key: 'soma' },
    });

    fireEvent.change(screen.getByLabelText('Valor inicial do campo Total'), {
      target: { value: 'etapas.pedido.valor * 2' },
    });
    expect(commands.updateStepField).toHaveBeenLastCalledWith({
      nodeId: 'revisar',
      fieldId: 'f-total',
      patch: { initial: 'etapas.pedido.valor * 2' },
    });
  });

  it('mostra junto do campo o problema do valor inicial', () => {
    renderBlock({ graph: flowWith(review), nodeId: 'revisar' });

    const input = screen.getByLabelText('Valor inicial do campo Total');

    expect(input.getAttribute('aria-invalid')).toBe('true');
  });
});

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

  it('mostra o problema da expressão da entrada e a lista de saídas vazia', () => {
    renderBlock({ graph: flowWith(analysis), nodeId: 'analise' });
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
