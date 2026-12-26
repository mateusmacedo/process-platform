import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import {
  CallableProcessesProvider,
  type CallableSource,
} from '../callable-processes';
import type { GraphNode } from '../model/blocks';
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

const readVersion = vi.fn<CallableSource['readVersion']>(
  async ({ version }) => {
    if (version === 1) {
      return { kind: 'ready', documentText: paymentText };
    }
    if (version === 2) {
      return { kind: 'ready', documentText: '{quebrado' };
    }
    return { kind: 'failed', message: 'O servidor não respondeu.' };
  },
);

const callable: CallableSource = {
  processes: [
    { definitionId: 'process-2', name: 'Pagamento', versions: [1, 2, 3] },
  ],
  readVersion,
};

beforeEach(() => {
  readVersion.mockClear();
});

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
  it('oferece todas as versões ativas, da mais nova para a mais antiga', () => {
    renderField(nodeWith({ label: 'Cobrança' }));

    const options = Array.from(field().options).map(
      (option) => option.textContent,
    );

    expect(options).toEqual([
      'Desenhado aqui',
      'Pagamento, versão 3',
      'Pagamento, versão 2',
      'Pagamento, versão 1',
    ]);
    expect(readVersion).not.toHaveBeenCalled();
  });

  it('lê a versão escolhida e chama com a cópia do desenho dela', async () => {
    const commands = renderField(nodeWith({ label: 'Cobrança' }));

    expect(field().value).toBe('');
    fireEvent.change(field(), { target: { value: 'process-2:1' } });

    await waitFor(() => expect(commands.updateBlock).toHaveBeenCalledTimes(1));
    expect(readVersion).toHaveBeenCalledWith({
      definitionId: 'process-2',
      version: 1,
    });
    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'billing',
      patch: {
        called: { definitionId: 'process-2', name: 'Pagamento', version: 1 },
        process: { nodes: [expect.objectContaining({ id: 'pay' })], edges: [] },
      },
    });
  });

  it('avisa a versão ilegível e a que o servidor não entregou, sem mudar o subprocesso', async () => {
    const commands = renderField(nodeWith({ label: 'Cobrança' }));

    fireEvent.change(field(), { target: { value: 'process-2:2' } });
    expect(
      await screen.findByText('Não foi possível ler essa versão do processo.'),
    ).toBeTruthy();
    fireEvent.change(field(), { target: { value: 'process-2:3' } });
    expect(await screen.findByText('O servidor não respondeu.')).toBeTruthy();

    expect(commands.updateBlock).not.toHaveBeenCalled();
  });

  it('volta ao desenho feito aqui, sem ler nenhuma versão', () => {
    const commands = renderField(
      nodeWith({
        label: 'Cobrança',
        called: { definitionId: 'process-2', name: 'Pagamento', version: 1 },
      }),
    );

    expect(field().value).toBe('process-2:1');
    expect(screen.getByText(/Cópia da versão 1 de Pagamento/)).toBeTruthy();
    fireEvent.change(field(), { target: { value: '' } });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'billing',
      patch: { called: undefined, cancelPropagation: undefined },
    });
    expect(readVersion).not.toHaveBeenCalled();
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

  it('mantém na lista a versão chamada que foi desativada', () => {
    renderField(
      nodeWith({
        label: 'Cobrança',
        called: { definitionId: 'process-2', name: 'Pagamento', version: 9 },
      }),
    );

    expect(field().selectedOptions[0]?.textContent).toBe('Pagamento, versão 9');
  });

  it('aceita a versão de qualquer profundidade, porque o limite de níveis é da validação do serviço', async () => {
    const deepText = serializeDocument({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph: {
        nodes: [
          {
            ...block({ id: 'outer', type: 'subprocess' }),
            data: {
              label: 'Fundo',
              process: { nodes: deepNodes(6), edges: [] },
            },
          },
        ],
        edges: [],
      },
    });
    readVersion.mockResolvedValueOnce({
      kind: 'ready',
      documentText: deepText,
    });
    const commands = renderField(nodeWith({ label: 'Cobrança' }));

    fireEvent.change(field(), { target: { value: 'process-2:1' } });

    await waitFor(() => expect(commands.updateBlock).toHaveBeenCalledTimes(1));
    expect(screen.queryByText(/níveis de subprocesso/)).toBeNull();
  });
});

function deepNodes(depth: number): GraphNode[] {
  const leaf = block({ id: 'leaf', type: 'task' });
  if (depth === 0) {
    return [leaf];
  }
  return [
    {
      ...block({ id: `sub-${depth}`, type: 'subprocess' }),
      data: {
        label: 'Sub',
        process: { nodes: deepNodes(depth - 1), edges: [] },
      },
    },
  ];
}

describe('SubprocessCallField: por onde a chamada começa', () => {
  it('mostra na versão escolhida que ela não tem um Início sem gatilho', () => {
    const called = { definitionId: 'process-2', name: 'Pagamento', version: 3 };
    render(
      <CallableProcessesProvider value={callable}>
        <SubprocessCallField
          node={nodeWith({ label: 'Cobrança', called })}
          issues={[
            {
              key: 'call-start:billing',
              severity: 'error',
              nodeId: 'billing',
              message: 'O processo chamado precisa ter um Início sem gatilho.',
            },
          ]}
          commands={{ updateBlock: vi.fn() }}
        />
      </CallableProcessesProvider>,
    );

    expect(field().ariaInvalid).toBe('true');
    expect(
      screen.getByText('O processo chamado precisa ter um Início sem gatilho.'),
    ).toBeDefined();
  });
});

describe('SubprocessCallField: propagação do cancelamento', () => {
  const CALLED = {
    definitionId: 'process-2',
    name: 'Pagamento',
    version: 1,
  };

  function propagation(): HTMLSelectElement {
    return screen.getByLabelText(
      'Se a execução mãe for cancelada',
    ) as HTMLSelectElement;
  }

  it('só aparece com a versão chamada, não no desenho feito aqui', () => {
    renderField(nodeWith({ label: 'Cobrança' }));

    expect(
      screen.queryByLabelText('Se a execução mãe for cancelada'),
    ).toBeNull();
  });

  it('oferece as duas opções e começa por cancelar a filha junto, que é o padrão', () => {
    renderField(nodeWith({ label: 'Cobrança', called: CALLED }));

    expect(Array.from(propagation().options).map((o) => o.textContent)).toEqual(
      ['Cancelar a filha junto', 'Deixar a filha terminar'],
    );
    expect(propagation().value).toBe('cancel');
    expect(
      screen.getByText(
        /a filha também é, e a mãe só fecha depois que a filha fecha/,
      ),
    ).toBeTruthy();
  });

  it('grava deixar a filha terminar quando a pessoa o escolhe', () => {
    const commands = renderField(
      nodeWith({ label: 'Cobrança', called: CALLED }),
    );

    fireEvent.change(propagation(), { target: { value: 'let-finish' } });
    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'billing',
      patch: { cancelPropagation: 'let-finish' },
    });
  });

  it('mostra a política gravada e, ao voltar ao padrão, apaga o campo', () => {
    const commands = renderField(
      nodeWith({
        label: 'Cobrança',
        called: CALLED,
        cancelPropagation: 'let-finish',
      }),
    );

    expect(propagation().value).toBe('let-finish');
    expect(screen.getByText(/segue até o fim sozinha/)).toBeTruthy();
    fireEvent.change(propagation(), { target: { value: 'cancel' } });

    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'billing',
      patch: { cancelPropagation: undefined },
    });
  });
});
