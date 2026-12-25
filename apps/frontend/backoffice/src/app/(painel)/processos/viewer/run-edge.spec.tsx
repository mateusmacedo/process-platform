import { fireEvent, render, screen, within } from '@testing-library/react';

import { exitKey } from '@/shared/process/step-marks';

import { DOCUMENT_VERSION } from '../model/document';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { ProcessRunViewer } from './process-run-viewer';

mockReactFlow();

const ANY_MARK = '.process-flow-mark';
const DEFAULT_MARK = '.process-flow-mark--default';
const ENTRY_EDGE = 'Conexão de Início para Valor alto?';
const YES_EDGE = 'Conexão de Valor alto? para Cotar, Sim';
const NO_EDGE = 'Conexão de Valor alto? para Pagar, Não';

interface VersionParams {
  readonly splitType?: string;
  readonly defaultBranchId?: string;
  /** O nome da conexão que sai do Início; sem ele, a versão é como as publicadas antes de o nome ser guardado. */
  readonly entryName?: string;
}

/** Texto publicado de Início > Valor alto? (Sim, com condição: Cotar; Não: Pagar). */
function versionText(params: VersionParams = {}): string {
  const { splitType = 'decision', defaultBranchId = 'no', entryName } = params;
  const entry = link({ source: 'start', target: 'high' });
  return JSON.stringify({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [
        block({ id: 'start', type: 'start', data: { label: 'Início' } }),
        block({
          id: 'high',
          type: splitType,
          data: {
            label: 'Valor alto?',
            defaultBranchId,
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
        entryName === undefined
          ? entry
          : { ...entry, data: { label: entryName } },
        link({ source: 'high', target: 'quote', sourceHandle: 'yes' }),
        link({ source: 'high', target: 'pay', sourceHandle: 'no' }),
      ],
    },
  });
}

interface ViewerParams {
  readonly documentText: string;
  readonly taken?: readonly string[];
}

function viewer({ documentText, taken = [] }: ViewerParams) {
  return (
    <ProcessRunViewer
      documentText={documentText}
      states={new Map()}
      takenExits={new Set(taken)}
    />
  );
}

function diagram() {
  return screen.getByLabelText('Diagrama da execução');
}

/** A conexão pelo nome que o leitor de tela anuncia, já desenhada. */
function findEdge(name: string) {
  return screen.findByRole('group', { name });
}

describe('RunEdgeView: nome da conexão', () => {
  it('mostra o nome dado à conexão no desenho da versão', async () => {
    render(
      viewer({ documentText: versionText({ entryName: 'Pedido recebido' }) }),
    );

    expect(await findEdge(`${ENTRY_EDGE}, Pedido recebido`)).toBeTruthy();
    expect(await within(diagram()).findByText('Pedido recebido')).toBeTruthy();
  });

  it('desenha a conexão sem nome das versões antigas', async () => {
    render(viewer({ documentText: versionText() }));

    expect(await findEdge(ENTRY_EDGE)).toBeTruthy();
  });
});

describe('RunEdgeView: sinal no começo da linha', () => {
  it.each([
    ['Decisão', 'decision'],
    ['Decisão inclusiva', 'inclusive-split'],
  ])(
    'põe a barra na conexão do ramo padrão da %s',
    async (_name, splitType) => {
      render(viewer({ documentText: versionText({ splitType }) }));

      const byDefault = await findEdge(`${NO_EDGE}, caminho padrão`);

      expect(byDefault.querySelectorAll(DEFAULT_MARK)).toHaveLength(1);
    },
  );

  it('não põe o losango vazio na conexão condicional que sai de desvio', async () => {
    render(viewer({ documentText: versionText() }));

    const conditional = await findEdge(YES_EDGE);

    expect(conditional.querySelector(ANY_MARK)).toBeNull();
  });

  it('segue o caminho padrão da versão mostrada', async () => {
    render(viewer({ documentText: versionText({ defaultBranchId: 'yes' }) }));

    const byDefault = await findEdge(`${YES_EDGE}, caminho padrão`);

    expect(byDefault.querySelectorAll(DEFAULT_MARK)).toHaveLength(1);
    expect((await findEdge(NO_EDGE)).querySelector(ANY_MARK)).toBeNull();
  });

  it('mantém a barra na conexão por onde a execução passou', async () => {
    render(
      viewer({
        documentText: versionText(),
        taken: [exitKey({ stepRef: 'high', exitId: 'no' })],
      }),
    );

    const taken = await findEdge(
      `${NO_EDGE}, caminho padrão, caminho percorrido`,
    );

    expect(taken.querySelectorAll(DEFAULT_MARK)).toHaveLength(1);
  });
});

describe('RunEdgeView: conexões do bloco selecionado', () => {
  async function selectSplit() {
    render(viewer({ documentText: versionText() }));
    fireEvent.click(
      await screen.findByRole('group', {
        name: 'Decisão exclusiva: Valor alto?',
      }),
    );
    await findEdge(`${ENTRY_EDGE}, chega ao bloco selecionado`);
  }

  it('etiqueta com "Chega" a que entra e com "Sai" as que saem, sem repetir ao leitor de tela', async () => {
    await selectSplit();

    const reaching = within(diagram()).getAllByText('Chega');
    const leaving = within(diagram()).getAllByText('Sai');

    expect(reaching).toHaveLength(1);
    expect(leaving).toHaveLength(2);
    for (const tag of [...reaching, ...leaving]) {
      expect(tag.getAttribute('aria-hidden')).toBe('true');
    }
  });

  it('mantém contínua, com a seta cheia, a linha que chega', async () => {
    await selectSplit();

    const edge = await findEdge(`${ENTRY_EDGE}, chega ao bloco selecionado`);
    const line = edge.querySelector<SVGPathElement>('.react-flow__edge-path');

    expect(line?.getAttribute('marker-end')).toContain('arrowclosed');
    expect(line?.getAttribute('stroke-dasharray')).toBeNull();
    expect(line?.style.strokeDasharray).toBeFalsy();
  });

  it('não mostra etiqueta sem bloco selecionado', async () => {
    render(viewer({ documentText: versionText() }));
    await findEdge(ENTRY_EDGE);

    expect(within(diagram()).queryByText('Chega')).toBeNull();
    expect(within(diagram()).queryByText('Sai')).toBeNull();
  });
});

describe('RunEdgeView: pontas presas na borda', () => {
  /**
   * Início em (0, 0) e Fim em (400, 100). NOTE: no jsdom todo bloco mede 1 por 1, e o círculo de 40 do evento fica no
   * centro dele: o do Início vai de -19,5 a 20,5.
   */
  function anchoredVersion(): string {
    const end = block({ id: 'end', type: 'end', data: { label: 'Fim' } });
    const anchors = {
      source: { side: 'right', at: 0.5 },
      target: { side: 'left', at: 0.5 },
    };
    return JSON.stringify({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph: {
        nodes: [
          block({ id: 'start', type: 'start', data: { label: 'Início' } }),
          { ...end, position: { x: 400, y: 100 } },
        ],
        edges: [
          { ...link({ source: 'start', target: 'end' }), data: { anchors } },
        ],
      },
    });
  }

  it('desenha a linha da versão no mesmo lugar do editor', async () => {
    render(viewer({ documentText: anchoredVersion() }));

    const edge = await findEdge('Conexão de Início para Fim');
    const line = edge.querySelector('.react-flow__edge-path');

    expect(line?.getAttribute('d')).toMatch(/^M20\.5 0\.5/);
    expect(line?.getAttribute('d')).toMatch(/L380\.5 100\.5$/);
  });
});
