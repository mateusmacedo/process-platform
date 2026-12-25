import { act, fireEvent, render, screen, within } from '@testing-library/react';

import { memoryDraftStore } from '../memory-draft-store-test-kit';
import type { Graph } from '../model/blocks';
import { block, link } from '../model/test-graph';
import { ProcessEditor } from '../process-editor';
import { mockReactFlow } from '../react-flow-test-setup';

mockReactFlow();

const ANY_MARK = '.process-flow-mark';
const DEFAULT_MARK = '.process-flow-mark--default';
const ENTRY_EDGE = 'Conexão de Início para Valor alto?';
const YES_EDGE = 'Conexão de Valor alto? para Cotar, Sim';
const NO_EDGE = 'Conexão de Valor alto? para Pagar, Não';

/** Início > Valor alto? (Sim, com condição: Cotar; Não, o caminho padrão: Pagar). */
function purchase(splitType = 'decision'): Graph {
  return {
    nodes: [
      block({ id: 'start', type: 'start', data: { label: 'Início' } }),
      block({
        id: 'high',
        type: splitType,
        data: {
          label: 'Valor alto?',
          defaultBranchId: 'no',
          branches: [
            { id: 'yes', label: 'Sim', condition: 'valor acima do limite' },
            { id: 'no', label: 'Não' },
          ],
        },
      }),
      block({ id: 'quote', type: 'task', data: { label: 'Cotar' } }),
      block({ id: 'pay', type: 'task', data: { label: 'Pagar' } }),
    ],
    edges: [
      link({ source: 'start', target: 'high' }),
      link({ source: 'high', target: 'quote', sourceHandle: 'yes' }),
      link({ source: 'high', target: 'pay', sourceHandle: 'no' }),
    ],
  };
}

function canvas() {
  return screen.getByLabelText('Canvas do processo');
}

/** A conexão pelo nome que o leitor de tela anuncia, já desenhada. */
function findEdge(name: string) {
  return screen.findByRole('group', { name });
}

async function selectBlock(label: string) {
  const title = await within(canvas()).findByText(label);
  const node = title.closest('.react-flow__node') as HTMLElement;
  fireEvent.keyDown(node, { key: 'Enter' });
}

describe('ProcessEdgeView: sinal no começo da linha', () => {
  it.each([
    ['Decisão', 'decision'],
    ['Decisão inclusiva', 'inclusive-split'],
  ])('põe a barra na conexão do ramo padrão da %s', async (_name, type) => {
    render(
      <ProcessEditor initial={purchase(type)} store={memoryDraftStore()} />,
    );

    const byDefault = await findEdge(`${NO_EDGE}, caminho padrão`);

    expect(byDefault.querySelectorAll(DEFAULT_MARK)).toHaveLength(1);
  });

  it('não põe o losango vazio na conexão condicional que sai de desvio', async () => {
    render(<ProcessEditor initial={purchase()} store={memoryDraftStore()} />);

    const conditional = await findEdge(YES_EDGE);

    expect(conditional.querySelector(ANY_MARK)).toBeNull();
  });

  it('leva a barra para outra conexão quando o caminho padrão muda, e a tira sem ele', async () => {
    render(<ProcessEditor initial={purchase()} store={memoryDraftStore()} />);
    await findEdge(`${NO_EDGE}, caminho padrão`);
    await selectBlock('Valor alto?');

    fireEvent.change(await screen.findByLabelText('Caminho padrão'), {
      target: { value: 'yes' },
    });

    const moved = await findEdge(`${YES_EDGE}, caminho padrão`);
    expect(moved.querySelectorAll(DEFAULT_MARK)).toHaveLength(1);
    expect((await findEdge(NO_EDGE)).querySelector(ANY_MARK)).toBeNull();

    fireEvent.change(screen.getByLabelText('Caminho padrão'), {
      target: { value: '' },
    });

    expect((await findEdge(YES_EDGE)).querySelector(ANY_MARK)).toBeNull();
  });
});

describe('ProcessEdgeView: nome da conexão', () => {
  it('mostra o nome dado à conexão depois de salvar e reabrir o editor', async () => {
    const store = memoryDraftStore();
    const { unmount } = render(
      <ProcessEditor initial={purchase()} store={store} />,
    );
    fireEvent.keyDown(await findEdge(ENTRY_EDGE), { key: 'Enter' });
    fireEvent.change(await screen.findByLabelText('Rótulo'), {
      target: { value: 'Pedido recebido' },
    });
    await act(async () => {
      fireEvent.click(screen.getByRole('button', { name: 'Salvar rascunho' }));
    });
    unmount();

    render(<ProcessEditor initial={purchase()} store={store} />);

    expect(await findEdge(`${ENTRY_EDGE}, Pedido recebido`)).toBeTruthy();
    expect(await within(canvas()).findByText('Pedido recebido')).toBeTruthy();
  });
});
