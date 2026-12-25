import type { Point } from '../model/blocks';
import type { ProcessEdge, ProcessNode } from '../process-graph';
import type { Area } from './line-area';
import type { PrintLevel } from './print-levels';
import {
  type BlockArea,
  type EdgeLine,
  type LevelGeometry,
  laneAreas,
} from './print-pages';

/** O nível medido: onde cada coisa está e os blocos e as ligações prontos para copiar em cada folha. */
export interface LevelMeasure extends LevelGeometry {
  readonly nodes: readonly ProcessNode[];
  readonly edges: readonly ProcessEdge[];
}

/** Um número do traço, inclusive o que o JavaScript escreve com expoente, como `5.6e-14`. */
const NUMBER = /-?\d+(?:\.\d+)?(?:e[+-]?\d+)?/g;

/**
 * Os pontos do traço desenhado pelo React Flow, com os cantos arredondados de volta ao canto vivo.
 *
 * WHY: o `d` do SVG é a linha que a pessoa vê; calcular o trajeto de novo aqui abriria a chance de o símbolo ficar fora
 * dela.
 */
export function pathPoints(path: string): Point[] {
  const numbers = (path.match(NUMBER) ?? []).map(Number);
  const points: Point[] = [];
  for (let index = 1; index < numbers.length; index += 2) {
    points.push({ x: numbers[index - 1], y: numbers[index] });
  }
  return points;
}

/** Diz se o React Flow já mediu o bloco na tela. */
export function isMeasured({ measured }: ProcessNode): boolean {
  return measured?.width !== undefined && measured.height !== undefined;
}

/** Os blocos nas coordenadas do nível; a exceção é gravada na posição relativa à etapa dona. */
export function blockAreas(nodes: readonly ProcessNode[]): BlockArea[] {
  const byId = new Map(nodes.map((node) => [node.id, node]));
  return nodes.map((node) => {
    const owner = byId.get(node.parentId ?? '');
    const left = node.position.x + (owner?.position.x ?? 0);
    const top = node.position.y + (owner?.position.y ?? 0);
    return {
      id: node.id,
      left,
      top,
      right: left + (node.measured?.width ?? 0),
      bottom: top + (node.measured?.height ?? 0),
    };
  });
}

/** WHY: a ligação de um ponto que o bloco não tem mais fica sem traço no canvas, e por isso não entra em folha nenhuma. */
function edgeLines(host: Element): EdgeLine[] {
  const lines: EdgeLine[] = [];
  for (const edge of host.querySelectorAll<SVGElement>('.react-flow__edge')) {
    const { id } = edge.dataset;
    const path = edge
      .querySelector('.react-flow__edge-path')
      ?.getAttribute('d');
    if (id && path) {
      lines.push({ id, points: pathPoints(path) });
    }
  }
  return lines;
}

/**
 * O que os blocos e as ligações desenham fora da própria caixa. NOTE: a forma entra por causa do losango, que passa da
 * altura da caixa quando tem muitas saídas.
 */
const OUTSIDE_THE_BOX = [
  '.process-edge-label',
  '.process-element > .process-block__text',
  '.process-exception__caption',
  '.process-port-name',
  '.process-shape',
  '.process-run-badge',
  '.process-run-progress',
].join(', ');

function textAreas(host: Element): Area[] {
  const origin = host
    .querySelector('.react-flow__viewport')
    ?.getBoundingClientRect();
  const areas: Area[] = [];
  for (const text of host.querySelectorAll(OUTSIDE_THE_BOX)) {
    const box = text.getBoundingClientRect();
    if (origin === undefined || box.width === 0) {
      continue;
    }
    areas.push({
      left: box.left - origin.left,
      top: box.top - origin.top,
      right: box.right - origin.left,
      bottom: box.bottom - origin.top,
    });
  }
  return areas;
}

/** O bloco na posição final, sem a medida: cada folha mede a cópia dela, e é isso que diz que ela está pronta. */
function unmeasured(node: ProcessNode): ProcessNode {
  return { ...node, measured: undefined };
}

export interface MeasureLevelParams {
  /** Onde o nível está desenhado, em tamanho natural e sem deslocamento. */
  readonly host: Element;
  readonly level: PrintLevel;
  readonly nodes: readonly ProcessNode[];
  readonly edges: readonly ProcessEdge[];
}

/** Lê do nível desenhado onde estão os blocos, os textos e o traço de cada ligação. */
export function measureLevel(params: MeasureLevelParams): LevelMeasure {
  const { host, level, nodes, edges } = params;
  const blocks = blockAreas(nodes);
  return {
    key: level.key,
    blocks,
    texts: textAreas(host),
    lines: edgeLines(host),
    lanes: laneAreas({ lanes: level.lanes, blocks }),
    nodes: nodes.map(unmeasured),
    edges,
  };
}
