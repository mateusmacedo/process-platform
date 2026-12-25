import { block, link } from '../model/test-graph';
import type { ProcessNode } from '../process-graph';
import {
  blockAreas,
  isMeasured,
  measureLevel,
  pathPoints,
} from './measure-level';
import { printLevels } from './print-levels';

interface NodeAtParams {
  readonly id: string;
  readonly x: number;
  readonly y: number;
  readonly parentId?: string;
}

function nodeAt({ id, x, y, parentId }: NodeAtParams): ProcessNode {
  return {
    id,
    type: 'task',
    position: { x, y },
    data: { label: id },
    measured: { width: 180, height: 64 },
    parentId,
  };
}

interface RectParams {
  readonly element: Element;
  readonly rect: DOMRect;
}

function placeAt({ element, rect }: RectParams) {
  element.getBoundingClientRect = () => rect;
}

describe('pathPoints', () => {
  it('lê o traço em degraus de volta aos cantos', () => {
    expect(
      pathPoints(
        'M90 64L 90,95Q 90,100 95,100L 195,100Q 200,100 200,105L200 140',
      ),
    ).toEqual([
      { x: 90, y: 64 },
      { x: 90, y: 95 },
      { x: 90, y: 100 },
      { x: 95, y: 100 },
      { x: 195, y: 100 },
      { x: 200, y: 100 },
      { x: 200, y: 105 },
      { x: 200, y: 140 },
    ]);
  });

  it('lê número negativo, quebrado e com expoente', () => {
    expect(pathPoints('M-8.5 0L 5.6e-14,-20')).toEqual([
      { x: -8.5, y: 0 },
      { x: 5.6e-14, y: -20 },
    ]);
    expect(pathPoints('')).toEqual([]);
  });
});

describe('blockAreas', () => {
  it('põe a exceção no lugar dela dentro da etapa dona', () => {
    const areas = blockAreas([
      nodeAt({ id: 'review', x: 100, y: 200 }),
      nodeAt({ id: 'late', x: 10, y: 48, parentId: 'review' }),
    ]);

    expect(areas).toEqual([
      { id: 'review', left: 100, top: 200, right: 280, bottom: 264 },
      { id: 'late', left: 110, top: 248, right: 290, bottom: 312 },
    ]);
  });

  it('dá tamanho zero ao bloco que ainda não foi medido', () => {
    const node = { ...nodeAt({ id: 'a', x: 0, y: 0 }), measured: undefined };

    expect(isMeasured(node)).toBe(false);
    expect(blockAreas([node])).toEqual([
      { id: 'a', left: 0, top: 0, right: 0, bottom: 0 },
    ]);
  });
});

describe('measureLevel', () => {
  it('lê do desenho o traço das ligações e os textos fora dos blocos', () => {
    const [level] = printLevels({
      document: {
        version: 2,
        lanes: [{ id: 'l', name: 'Compras', width: 256 }],
        graph: {
          nodes: [
            block({ id: 'a', type: 'task' }),
            block({ id: 'b', type: 'task' }),
          ],
          edges: [link({ source: 'a', target: 'b' })],
        },
      },
    });
    const host = document.createElement('div');
    host.innerHTML = `
      <div class="react-flow__viewport">
        <svg><g class="react-flow__edge" data-id="a-out-b"><path class="react-flow__edge-path" d="M90 64L90 200" /></g></svg>
        <svg><g class="react-flow__edge" data-id="lost"></g></svg>
        <div class="process-edge-label">Sim</div>
        <div class="process-element"><div class="process-block__text">Início</div></div>
        <div class="process-activity"><div class="process-block__text">Conferir</div></div>
        <span class="process-run-badge"></span>
      </div>`;
    const viewport = host.querySelector('.react-flow__viewport');
    const label = host.querySelector('.process-edge-label');
    const name = host.querySelector('.process-element > .process-block__text');
    const inside = host.querySelector(
      '.process-activity > .process-block__text',
    );
    if (!viewport || !label || !name || !inside) {
      throw new Error('O desenho do teste não tem a janela e os textos.');
    }
    placeAt({ element: viewport, rect: new DOMRect(-1000, 0, 500, 500) });
    placeAt({ element: label, rect: new DOMRect(-930, 120, 40, 20) });
    placeAt({ element: name, rect: new DOMRect(-880, 10, 90, 20) });
    placeAt({ element: inside, rect: new DOMRect(-990, 210, 90, 20) });

    const measure = measureLevel({
      host,
      level,
      nodes: [
        nodeAt({ id: 'a', x: 0, y: 0 }),
        nodeAt({ id: 'b', x: 0, y: 200 }),
      ],
      edges: level.graph.edges.map((edge) => ({ ...edge })),
    });

    expect(measure.lines).toEqual([
      {
        id: 'a-out-b',
        points: [
          { x: 90, y: 64 },
          { x: 90, y: 200 },
        ],
      },
    ]);
    expect(measure.texts).toEqual([
      { left: 70, top: 120, right: 110, bottom: 140 },
      { left: 120, top: 10, right: 210, bottom: 30 },
    ]);
    expect(measure.lanes).toEqual([
      { id: 'l', name: 'Compras', left: 0, top: -64, right: 256, bottom: 328 },
    ]);
    expect(measure.nodes.some(isMeasured)).toBe(false);
  });
});
