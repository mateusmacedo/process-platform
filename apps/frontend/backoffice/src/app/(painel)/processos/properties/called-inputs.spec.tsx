import { fireEvent, render, screen } from '@testing-library/react';

import type { BlockData } from '../model/blocks';
import { block } from '../model/test-graph';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { CalledInputs } from './called-inputs';

const CALLED = { definitionId: 'p-2', name: 'Pagamento', version: 2 };

function reading(...expressions: readonly string[]): BlockData['process'] {
  return {
    nodes: expressions.map((subject, index) =>
      block({
        id: `t-${index}`,
        type: 'human-task',
        data: { label: 'Pagar', subject },
      }),
    ),
    edges: [],
  };
}

function open(data: Partial<BlockData>) {
  const commands = { addMapping: vi.fn() };
  const [node] = toProcessGraph({
    nodes: [block({ id: 'sub', type: 'subprocess', data })],
    edges: [],
  }).nodes;
  render(<CalledInputs node={node as ProcessNode} commands={commands} />);
  return commands;
}

describe('CalledInputs', () => {
  it('diz as entradas que a versão chamada lê e põe na lista a que falta', () => {
    const commands = open({
      called: CALLED,
      process: reading('entrada.valor', 'entrada.numero'),
      dataInputs: [{ id: 'i', key: 'valor', expression: 'etapas.a.b' }],
    });

    expect(
      screen.getByText('Entradas que Pagamento lê da chamada'),
    ).toBeDefined();
    expect(screen.getByText('Na lista')).toBeDefined();
    expect(
      screen.queryByRole('button', { name: 'Adicionar a entrada valor' }),
    ).toBeNull();

    fireEvent.click(
      screen.getByRole('button', { name: 'Adicionar a entrada numero' }),
    );

    expect(commands.addMapping).toHaveBeenCalledWith({
      nodeId: 'sub',
      list: 'dataInputs',
      key: 'numero',
    });
  });

  it('diz que a versão chamada não lê entrada nenhuma', () => {
    open({ called: CALLED, process: reading('"Pagar"') });

    expect(
      screen.getByText('Pagamento não lê nenhuma entrada da chamada.'),
    ).toBeDefined();
  });

  it('não aparece no subprocesso desenhado aqui', () => {
    open({ process: reading('entrada.valor') });

    expect(screen.queryByText(/da chamada/)).toBeNull();
  });
});
