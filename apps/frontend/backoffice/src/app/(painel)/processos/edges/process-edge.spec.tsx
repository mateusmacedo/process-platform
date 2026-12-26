import {
  act,
  cleanup,
  fireEvent,
  render,
  screen,
  within,
} from '@testing-library/react';

import { memoryDraftStore } from '../memory-draft-store-test-kit';
import type { Graph, GraphNode, LinkData } from '../model/blocks';
import type { LabeledEdge } from '../model/editing';
import { block, link } from '../model/test-graph';
import { ProcessEditor } from '../process-editor';
import { mockReactFlow } from '../react-flow-test-setup';
import type { DocumentValidator } from '../use-document-validation';

mockReactFlow();

const ANY_MARK = '.process-flow-mark';
const DEFAULT_MARK = '.process-flow-mark--default';
const ENTRY_EDGE = 'Conexão de Início para Valor alto?';
const YES_EDGE = 'Conexão de Valor alto? para Cotar, Sim';
const NO_EDGE = 'Conexão de Valor alto? para Pagar, Não';
const YES_EDGE_ID = 'high-yes-quote';
const EDGE_PROBLEM = 'Valor alto?: a conexão para "Cotar" fecha um ciclo.';
const PROBLEM_TAG = `Problema: ${EDGE_PROBLEM}`;

/** A validação espera a edição acalmar antes de pedir ao serviço; o teste dá folga a essa espera. */
const SETTLE_MS = 3000;

/** O serviço simulado: acusa um problema na conexão do Sim. */
const refuseYesEdge: DocumentValidator = async () => ({
  ok: true,
  value: {
    issues: [
      {
        key: `undeclared-loop:${YES_EDGE_ID}`,
        code: 'undeclared-loop',
        severity: 'error',
        edgeId: YES_EDGE_ID,
        message: EDGE_PROBLEM,
      },
    ],
    levels: [],
  },
});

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

describe('ProcessEdgeView: conexão com problema', () => {
  async function findEdgeWithProblem() {
    render(
      <ProcessEditor
        initial={purchase()}
        store={memoryDraftStore()}
        validator={refuseYesEdge}
      />,
    );
    return screen.findByRole(
      'group',
      { name: `${YES_EDGE}. ${PROBLEM_TAG}` },
      { timeout: SETTLE_MS },
    );
  }

  it('escreve o problema numa etiqueta ao lado da linha, que o nome da conexão já diz ao leitor de tela', async () => {
    await findEdgeWithProblem();

    const tag = within(canvas()).getByText(PROBLEM_TAG);

    expect(tag.closest('[aria-hidden="true"]')).toBeTruthy();
    expect(tag.closest('.process-edge-label--problem')).toBeTruthy();
  });

  it('continua em linha contínua, com a seta cheia', async () => {
    const edge = await findEdgeWithProblem();

    const line = edge.querySelector<SVGPathElement>('.react-flow__edge-path');

    expect(line?.getAttribute('marker-end')).toContain('arrowclosed');
    expect(line?.getAttribute('stroke-dasharray')).toBeNull();
    expect(line?.style.strokeDasharray).toBeFalsy();
  });

  it('não põe etiqueta nas conexões sem problema', async () => {
    await findEdgeWithProblem();

    expect(
      document.querySelectorAll('.process-edge-label--problem'),
    ).toHaveLength(1);
  });

  it('não põe o botão de inserir bloco na ligação de dados', async () => {
    const base = purchase();
    render(
      <ProcessEditor
        initial={{
          nodes: [
            ...base.nodes,
            block({
              id: 'order',
              type: 'data-object',
              data: { label: 'Pedido' },
            }),
          ],
          edges: [...base.edges, link({ source: 'order', target: 'pay' })],
        }}
        store={memoryDraftStore()}
      />,
    );

    expect(await findEdge('Dado Pedido, lido por Pagar')).toBeTruthy();
    expect(
      screen.getAllByRole('button', { name: /^Inserir bloco na/ }),
    ).toHaveLength(base.edges.length);
  });

  it('mantém o botão de inserir bloco na conexão com problema', async () => {
    await findEdgeWithProblem();

    expect(
      screen.getByRole('button', {
        name: 'Inserir bloco na conexão de Valor alto? para Cotar',
      }),
    ).toBeTruthy();
  });
});

describe('ProcessEdgeView: pontas presas na borda', () => {
  const FLOW = 'Conexão de Início para Fim';

  /**
   * Início em (0, 0) e Fim em (400, 100). NOTE: no jsdom todo bloco mede 1 por 1, e o círculo de 40 do evento fica no
   * centro dele: o do Início vai de -19,5 a 20,5.
   */
  function flow(data?: LinkData): Graph<GraphNode, LabeledEdge> {
    const edge = link({ source: 'start', target: 'end' });
    return {
      nodes: [
        block({ id: 'start', type: 'start', data: { label: 'Início' } }),
        {
          ...block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
          position: { x: 400, y: 100 },
        },
      ],
      edges: [data === undefined ? edge : { ...edge, data }],
    };
  }

  async function drawFlow(data?: LinkData) {
    render(<ProcessEditor initial={flow(data)} store={memoryDraftStore()} />);
    const edge = await findEdge(FLOW);
    const line = edge.querySelector('.react-flow__edge-path');
    return { edge, path: line?.getAttribute('d') ?? '' };
  }

  function gripPlace(edge: HTMLElement, end: 'source' | 'target') {
    const grip = edge.querySelector(`.react-flow__edgeupdater-${end}`);
    return [grip?.getAttribute('cx'), grip?.getAttribute('cy')];
  }

  it('desenha a linha de um lado ao outro, no lugar em que cada ponta foi presa', async () => {
    const { path } = await drawFlow({
      anchors: {
        source: { side: 'right', at: 0.5 },
        target: { side: 'left', at: 0.5 },
      },
    });

    expect(path).toMatch(/^M20\.5 0\.5/);
    expect(path).toMatch(/L380\.5 100\.5$/);
  });

  it('prende uma ponta só e deixa a outra no ponto de ligação', async () => {
    const plain = await drawFlow();
    cleanup();
    const anchored = await drawFlow({
      anchors: { source: { side: 'left', at: 0.5 } },
    });

    expect(anchored.path).toMatch(/^M-19\.5 0\.5/);
    expect(plain.path).not.toMatch(/^M-19\.5 0\.5/);
    expect(anchored.path.split('L').at(-1)).toBe(plain.path.split('L').at(-1));
  });

  it('põe a alça de cada ponta onde a linha toca o bloco', async () => {
    const { edge } = await drawFlow({
      anchors: {
        source: { side: 'right', at: 0.5 },
        target: { side: 'left', at: 0.5 },
      },
    });

    expect(gripPlace(edge, 'source')).toEqual(['30.5', '0.5']);
    expect(gripPlace(edge, 'target')).toEqual(['370.5', '100.5']);
  });
});

describe('ProcessEdgeView: camada do rótulo', () => {
  function layerOf(element: Element | null | undefined): number {
    return Number((element as HTMLElement | SVGElement).style.zIndex);
  }

  async function layersOf(edgeName: string) {
    const edge = await findEdge(edgeName);
    const insert = screen.getByRole('button', {
      name: `Inserir bloco na ${edgeName.replace('Conexão', 'conexão')}`,
    });
    return {
      line: layerOf(edge.closest('svg')),
      label: layerOf(insert.closest('.process-edge-label')),
    };
  }

  it('sobe com a linha quando o bloco dela é selecionado, para o botão de inserir seguir à mão', async () => {
    render(<ProcessEditor initial={purchase()} store={memoryDraftStore()} />);
    const before = await layersOf(ENTRY_EDGE);

    await selectBlock('Início');

    const after = await layersOf(ENTRY_EDGE);
    expect(after.line).toBeGreaterThan(before.line);
    expect(after.label).toBe(after.line);
  });
});
