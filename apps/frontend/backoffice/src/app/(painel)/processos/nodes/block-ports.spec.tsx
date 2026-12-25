import { render } from '@testing-library/react';
import { ReactFlowProvider } from '@xyflow/react';

import type { PortNode } from '../model/ports';
import { decisionBranches } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { BlockPorts } from './block-node';

const updateNodeInternals = vi.fn();

vi.mock('@xyflow/react', async (importOriginal) => ({
  ...(await importOriginal<object>()),
  useUpdateNodeInternals: () => updateNodeInternals,
}));

mockReactFlow();

function decisionWith(branches: PortNode['data']['branches']): PortNode {
  return { type: 'decision', data: { label: 'Aprovado?', branches } };
}

function ports(node: PortNode) {
  return (
    <ReactFlowProvider>
      <BlockPorts id="high" node={node} />
    </ReactFlowProvider>
  );
}

describe('BlockPorts: aviso ao React Flow', () => {
  beforeEach(() => updateNodeInternals.mockClear());

  it('não avisa na montagem, para o enquadramento inicial contar com todos os blocos', () => {
    render(ports(decisionWith(decisionBranches)));

    expect(updateNodeInternals).not.toHaveBeenCalled();
  });

  it('avisa uma vez quando uma saída entra ou sai', () => {
    const { rerender } = render(ports(decisionWith(decisionBranches)));

    rerender(ports(decisionWith(decisionBranches.slice(0, 1))));

    expect(updateNodeInternals).toHaveBeenCalledExactlyOnceWith('high');
  });
});
