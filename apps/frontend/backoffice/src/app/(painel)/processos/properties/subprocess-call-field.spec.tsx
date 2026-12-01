import { fireEvent, render, screen } from '@testing-library/react';

import { CallableProcessesProvider } from '../callable-processes';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block } from '../model/test-graph';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { SubprocessCallField } from './subprocess-call-field';

const paymentText = serializeDocument({
  version: DOCUMENT_VERSION,
  lanes: [],
  graph: {
    nodes: [block({ id: 'pay', type: 'task', data: { label: 'Pagar' } })],
    edges: [],
  },
});

const callable = [
  {
    definitionId: 'process-2',
    name: 'Pagamento',
    versions: [
      { version: 1, documentText: paymentText },
      { version: 2, documentText: '{quebrado' },
    ],
  },
];

function nodeWith(data: ProcessNode['data']): ProcessNode {
  const [node] = toProcessGraph({
    nodes: [{ ...block({ id: 'billing', type: 'subprocess' }), data }],
    edges: [],
  }).nodes;
  return node as ProcessNode;
}

function renderField(node: ProcessNode) {
  const commands = { updateBlock: vi.fn() };
  render(
    <CallableProcessesProvider value={callable}>
      <SubprocessCallField node={node} commands={commands} />
    </CallableProcessesProvider>,
  );
  return commands;
}

function field(): HTMLSelectElement {
  return screen.getByLabelText('Desenho do subprocesso') as HTMLSelectElement;
}

describe('SubprocessCallField', () => {
  it('chama uma versão publicada, com a cópia do desenho dela', () => {
    const commands = renderField(nodeWith({ label: 'Cobrança' }));

    expect(field().value).toBe('');
    fireEvent.change(field(), { target: { value: 'process-2:1' } });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'billing',
      patch: {
        called: { definitionId: 'process-2', name: 'Pagamento', version: 1 },
        process: { nodes: [expect.objectContaining({ id: 'pay' })], edges: [] },
      },
    });
  });

  it('volta ao desenho feito aqui e avisa a versão que não pôde ser lida', () => {
    const commands = renderField(
      nodeWith({
        label: 'Cobrança',
        called: { definitionId: 'process-2', name: 'Pagamento', version: 1 },
      }),
    );

    expect(field().value).toBe('process-2:1');
    expect(screen.getByText(/Cópia da versão 1 de Pagamento/)).toBeTruthy();
    fireEvent.change(field(), { target: { value: 'process-2:2' } });
    expect(
      screen.getByText('Não foi possível ler essa versão do processo.'),
    ).toBeTruthy();
    fireEvent.change(field(), { target: { value: '' } });

    expect(commands.updateBlock).toHaveBeenCalledTimes(1);
    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'billing',
      patch: { called: undefined },
    });
  });

  it('mantém na lista a chamada a um processo que saiu do catálogo', () => {
    renderField(
      nodeWith({
        label: 'Cobrança',
        called: { definitionId: 'gone', name: 'Antigo', version: 4 },
      }),
    );

    expect(field().selectedOptions[0]?.textContent).toBe('Antigo, versão 4');
  });
});
