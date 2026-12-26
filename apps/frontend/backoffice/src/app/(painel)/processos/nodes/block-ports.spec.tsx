import { render, screen } from '@testing-library/react';
import { ReactFlowProvider } from '@xyflow/react';

import { EdgeDisplayProvider } from '../edges/edge-display-context';
import type { PortNode } from '../model/ports';
import { block, decisionBranches, link } from '../model/test-graph';
import {
  edgeDisplays,
  type ProcessEdge,
  toProcessGraph,
} from '../process-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { BlockPorts } from './block-ports';

const updateNodeInternals = vi.fn();

vi.mock('@xyflow/react', async (importOriginal) => ({
  ...(await importOriginal<object>()),
  useUpdateNodeInternals: () => updateNodeInternals,
}));

mockReactFlow();

function decisionWith(branches: PortNode['data']['branches']): PortNode {
  return { type: 'decision', data: { label: 'Aprovado?', branches } };
}

interface PortsParams {
  readonly node: PortNode;
  /** As conexões que o canvas tem. */
  readonly edges?: ProcessEdge[];
}

function ports({ node, edges = [] }: PortsParams) {
  return (
    <ReactFlowProvider initialEdges={edges}>
      <BlockPorts id="high" node={node} />
    </ReactFlowProvider>
  );
}

describe('BlockPorts: aviso ao React Flow', () => {
  beforeEach(() => updateNodeInternals.mockClear());

  it('não avisa na montagem, para o enquadramento inicial contar com todos os blocos', () => {
    render(ports({ node: decisionWith(decisionBranches) }));

    expect(updateNodeInternals).not.toHaveBeenCalled();
  });

  it('avisa uma vez quando uma saída entra ou sai', () => {
    const { rerender } = render(
      ports({ node: decisionWith(decisionBranches) }),
    );

    rerender(ports({ node: decisionWith(decisionBranches.slice(0, 1)) }));

    expect(updateNodeInternals).toHaveBeenCalledExactlyOnceWith('high');
  });
});

describe('BlockPorts: saídas com nome', () => {
  it('põe cada saída no lugar dela da borda, sem mudar o id do ponto', () => {
    render(ports({ node: decisionWith(decisionBranches) }));

    const yes = screen.getByLabelText('Ramo Sim de Aprovado?');
    const no = screen.getByLabelText('Ramo Não de Aprovado?');

    expect([yes.dataset.handleid, no.dataset.handleid]).toEqual(['yes', 'no']);
    expect([yes.style.left, yes.style.top]).toEqual(['25%', '75%']);
    expect([no.style.left, no.style.top]).toEqual(['75%', '75%']);
  });

  it('mostra ao lado do ponto o nome da saída sem conexão, à esquerda ou à direita conforme o lado', () => {
    render(ports({ node: decisionWith(decisionBranches) }));

    expect(screen.getByText('Sim').className).toContain(
      'process-port-name--left',
    );
    expect(screen.getByText('Não').className).toContain(
      'process-port-name--right',
    );
  });

  it('deixa o nome com a conexão quando algo já sai pela saída', () => {
    const taken = link({
      source: 'high',
      target: 'quote',
      sourceHandle: 'yes',
    });

    render(ports({ node: decisionWith(decisionBranches), edges: [taken] }));

    expect(screen.queryByText('Sim')).toBeNull();
    expect(screen.getByText('Não')).toBeTruthy();
    expect(screen.getByLabelText('Ramo Sim de Aprovado?')).toBeTruthy();
  });

  it('mantém o nome da saída que só tem ligação de dados', () => {
    const write = link({
      source: 'high',
      target: 'order',
      sourceHandle: 'yes',
    });
    const displays = edgeDisplays(
      toProcessGraph({
        nodes: [
          { ...block({ id: 'high', type: 'task' }) },
          block({ id: 'order', type: 'data-object' }),
        ],
        edges: [write],
      }),
    );

    render(
      <EdgeDisplayProvider value={displays}>
        {ports({ node: decisionWith(decisionBranches), edges: [write] })}
      </EdgeDisplayProvider>,
    );

    expect(screen.getByText('Sim')).toBeTruthy();
  });

  it('não escreve nome na saída normal da tarefa humana com prazo', () => {
    const { container } = render(
      ports({
        node: {
          type: 'human-task',
          data: { label: 'Conferir', dueIn: { amount: 2, unit: 'days' } },
        },
      }),
    );

    const names = [...container.querySelectorAll('.process-port-name')];
    expect(names.map((name) => name.textContent)).toEqual(['Prazo expirado']);
  });
});
