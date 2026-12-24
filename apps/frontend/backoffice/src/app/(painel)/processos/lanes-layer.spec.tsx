import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { type Node, ReactFlow } from '@xyflow/react';

import { type LaneResize, LanesLayer } from './lanes-layer';
import { LANE_WIDTH, type Lane } from './model/document';
import { mockReactFlow } from './react-flow-test-setup';

mockReactFlow();

const STYLESHEET = join(import.meta.dirname, '../../../scss/_custom.scss');

const twoLanes: readonly Lane[] = [
  { id: 'sales', name: 'Vendas', width: LANE_WIDTH },
  { id: 'finance', name: 'Financeiro', width: 320 },
];

interface LayerSetup {
  readonly lanes?: readonly Lane[];
  readonly nodes?: Node[];
  readonly onResizeLane?: (change: LaneResize) => void;
}

function renderLayer(setup: LayerSetup = {}) {
  const { lanes = twoLanes, nodes = [], onResizeLane } = setup;
  render(
    <div style={{ width: 800, height: 600 }}>
      <ReactFlow nodes={nodes} edges={[]}>
        <LanesLayer lanes={lanes} onResizeLane={onResizeLane} />
      </ReactFlow>
    </div>,
  );
}

/** Um bloco com o tamanho declarado, para a conta não depender da medida do navegador. */
function blockAt(y: number): Node {
  return {
    id: `block-${y}`,
    position: { x: 0, y },
    data: { label: `Bloco em ${y}` },
    width: 180,
    height: 64,
  };
}

function laneOf(name: string): HTMLElement {
  const lane = screen.getByText(name).closest<HTMLElement>('.process-lane');
  if (!lane) {
    throw new Error(`A raia ${name} não está na tela.`);
  }
  return lane;
}

interface Box {
  readonly top: number;
  readonly height: number;
}

function verticalBox(element: HTMLElement): Box {
  return {
    top: Number.parseFloat(element.style.top),
    height: Number.parseFloat(element.style.height),
  };
}

/** A regra sem aninhamento que a folha de estilo do painel tem para o seletor. */
function styleRule(selector: string): string {
  const source = readFileSync(STYLESHEET, 'utf8');
  const start = source.indexOf(`\n${selector} {`);
  if (start < 0) {
    throw new Error(`A folha de estilo não tem regra para ${selector}.`);
  }
  return source.slice(start, source.indexOf('\n}', start) + 2);
}

/** As regras da raia na página, com a cor de borda que o tema do CoreUI daria. */
function laneStylesheet(): HTMLStyleElement {
  const stylesheet = document.createElement('style');
  stylesheet.textContent = [
    ':root { --cui-border-color: #ccc; }',
    styleRule('.process-lane'),
    styleRule('.process-lane__name'),
  ].join('\n');
  return stylesheet;
}

describe('LanesLayer', () => {
  it('desenha uma coluna por raia, com o nome dela', async () => {
    renderLayer();

    expect(await screen.findByText('Vendas')).toBeTruthy();
    expect(screen.getByText('Financeiro')).toBeTruthy();
  });

  it('não desenha nada sem raias', () => {
    renderLayer({ lanes: [], nodes: [blockAt(0)] });

    expect(document.querySelector('.process-lanes')).toBeNull();
  });

  it('não tem alça quando ninguém recebe o pedido de largura', async () => {
    renderLayer();
    await screen.findByText('Vendas');

    expect(screen.queryByRole('separator')).toBeNull();
  });

  it('pede a largura nova a cada movimento do arraste da borda', async () => {
    const onResizeLane = vi.fn();
    renderLayer({ onResizeLane });
    const handle = await screen.findByRole('separator', {
      name: 'Largura da raia Vendas',
    });

    fireEvent.pointerDown(handle, { clientX: 256, pointerId: 1 });
    fireEvent.pointerMove(handle, { clientX: 300, pointerId: 1 });
    fireEvent.pointerMove(handle, { clientX: 240, pointerId: 1 });
    fireEvent.pointerUp(handle, { clientX: 240, pointerId: 1 });
    fireEvent.pointerMove(handle, { clientX: 400, pointerId: 1 });

    expect(onResizeLane.mock.calls).toEqual([
      [{ laneId: 'sales', width: 300 }],
      [{ laneId: 'sales', width: 240 }],
    ]);
  });

  it('muda a largura pelo teclado, um passo da grade por vez', async () => {
    const onResizeLane = vi.fn();
    renderLayer({ onResizeLane });
    const handle = await screen.findByRole('separator', {
      name: 'Largura da raia Financeiro',
    });

    expect(handle.getAttribute('aria-valuenow')).toBe('320');
    fireEvent.keyDown(handle, { key: 'ArrowRight' });
    fireEvent.keyDown(handle, { key: 'ArrowLeft' });
    fireEvent.keyDown(handle, { key: 'Enter' });

    expect(onResizeLane.mock.calls).toEqual([
      [{ laneId: 'finance', width: 336 }],
      [{ laneId: 'finance', width: 304 }],
    ]);
  });
});

describe('LanesLayer: comprimento da raia', () => {
  it('sem blocos, começa no topo do canvas e tem o comprimento mínimo', async () => {
    renderLayer();
    await screen.findByText('Vendas');

    expect(verticalBox(laneOf('Vendas'))).toEqual({ top: 0, height: 480 });
  });

  it('passa do último bloco, com a folga de baixo', async () => {
    renderLayer({ nodes: [blockAt(64), blockAt(600)] });
    await screen.findByText('Vendas');

    await waitFor(() =>
      expect(verticalBox(laneOf('Vendas'))).toEqual({ top: 0, height: 728 }),
    );
  });

  it('sobe acima do primeiro bloco, para o nome não ficar coberto', async () => {
    renderLayer({ nodes: [blockAt(-100), blockAt(0)] });
    await screen.findByText('Vendas');

    await waitFor(() =>
      expect(verticalBox(laneOf('Vendas'))).toEqual({
        top: -164,
        height: 644,
      }),
    );
  });

  it('dá à alça o mesmo começo e o mesmo comprimento da raia', async () => {
    renderLayer({ nodes: [blockAt(0), blockAt(600)], onResizeLane: vi.fn() });
    const handle = await screen.findByRole('separator', {
      name: 'Largura da raia Vendas',
    });

    await waitFor(() =>
      expect(verticalBox(handle)).toEqual({ top: -64, height: 792 }),
    );
    expect(verticalBox(laneOf('Vendas'))).toEqual(verticalBox(handle));
  });

  it('começa a raia vizinha sobre a borda direita da anterior', async () => {
    renderLayer();
    await screen.findByText('Vendas');

    const sales = laneOf('Vendas').style;
    const finance = laneOf('Financeiro').style;

    expect(sales.width).toBe('257px');
    expect([finance.left, finance.width]).toEqual(['256px', '321px']);
  });
});

describe('LanesLayer: forma da raia', () => {
  let stylesheet: HTMLStyleElement;

  beforeEach(() => {
    stylesheet = laneStylesheet();
    document.head.append(stylesheet);
  });

  afterEach(() => {
    stylesheet.remove();
  });

  it('põe o nome dentro da forma, no topo dela', async () => {
    renderLayer();
    const name = await screen.findByText('Vendas');

    expect(laneOf('Vendas').firstElementChild).toBe(name);
  });

  it('fecha as quatro bordas, em linha simples contínua e cantos retos', async () => {
    renderLayer();
    await screen.findByText('Vendas');

    const style = getComputedStyle(laneOf('Vendas'));

    expect([
      style.borderTopStyle,
      style.borderRightStyle,
      style.borderBottomStyle,
      style.borderLeftStyle,
    ]).toEqual(['solid', 'solid', 'solid', 'solid']);
    expect([
      style.borderTopWidth,
      style.borderRightWidth,
      style.borderBottomWidth,
      style.borderLeftWidth,
    ]).toEqual(['1px', '1px', '1px', '1px']);
    expect([
      style.borderTopLeftRadius,
      style.borderTopRightRadius,
      style.borderBottomRightRadius,
      style.borderBottomLeftRadius,
    ]).toEqual(['0px', '0px', '0px', '0px']);
  });

  it('não separa o nome do conteúdo por linha nem por faixa', async () => {
    renderLayer();
    const name = await screen.findByText('Vendas');

    const style = getComputedStyle(name);

    expect(style.borderBottomStyle).toBe('none');
    expect(style.backgroundColor).toBe('rgba(0, 0, 0, 0)');
    expect(laneOf('Vendas').childElementCount).toBe(1);
  });
});
