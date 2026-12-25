import { block, link } from '../model/test-graph';
import type { ProcessNode } from '../process-graph';
import { runEdges } from '../viewer/run-graph';
import { type PrintLevel, printLevels } from './print-levels';
import type { EdgeLine } from './print-pages';
import { DEFAULT_FORMAT } from './print-paper';
import {
  type MeasuredLevel,
  type PlannedSheet,
  printPlan,
  sheetEdges,
  sheetNodes,
} from './print-plan';

const FAR = 1500;

interface AtParams {
  readonly id: string;
  readonly y: number;
  readonly type?: string;
}

function at({ id, y, type = 'task' }: AtParams) {
  return { ...block({ id, type }), position: { x: 0, y } };
}

/** Início e revisão na primeira folha; a aprovação, com a exceção presa a ela, na segunda. */
function tallLevel(): PrintLevel {
  const [level] = printLevels({
    document: {
      version: 2,
      lanes: [],
      graph: {
        nodes: [
          at({ id: 'start', y: 0, type: 'start' }),
          at({ id: 'review', y: 200 }),
          at({ id: 'approve', y: FAR }),
          {
            ...at({ id: 'late', y: 48, type: 'exception' }),
            parentId: 'approve',
          },
          at({ id: 'end', y: FAR + 300, type: 'end' }),
        ],
        edges: [
          link({ source: 'start', target: 'review' }),
          link({ source: 'review', target: 'approve' }),
          link({ source: 'late', target: 'end' }),
        ],
      },
    },
  });
  return level;
}

function areaOf(node: ProcessNode) {
  const top = node.parentId === undefined ? node.position.y : FAR + 48;
  return { id: node.id, left: 0, top, right: 180, bottom: top + 64 };
}

interface LineDownParams {
  readonly id: string;
  readonly from: number;
  readonly to: number;
}

function lineDown({ id, from, to }: LineDownParams): EdgeLine {
  return {
    id,
    points: [
      { x: 90, y: from },
      { x: 90, y: to },
    ],
  };
}

function measuredLevel(level: PrintLevel): MeasuredLevel {
  const { graph, marks } = level;
  return {
    level,
    measure: {
      key: level.key,
      blocks: graph.nodes.map(areaOf),
      texts: [],
      lines: [
        lineDown({ id: 'start-out-review', from: 64, to: 200 }),
        lineDown({ id: 'review-out-approve', from: 264, to: FAR }),
        lineDown({ id: 'late-out-end', from: FAR + 112, to: FAR + 300 }),
      ],
      lanes: [],
      nodes: graph.nodes,
      edges: runEdges({ graph, takenEdges: marks.takenEdges }),
    },
  };
}

/** Cada símbolo da folha como a letra e a outra folha, como "A2". */
function symbolsOf({ breaks }: PlannedSheet): string[] {
  return breaks.map(({ letter, otherSheet }) => `${letter}${otherSheet}`);
}

describe('printPlan', () => {
  it('entrega a cada folha os símbolos dela', () => {
    const { sheets } = printPlan({
      levels: [measuredLevel(tallLevel())],
      format: DEFAULT_FORMAT,
    });

    expect(sheets).toHaveLength(2);
    expect(sheets.map(symbolsOf)).toEqual([['A2'], ['A1']]);
  });

  it('fica sem folha quando nenhum nível foi medido', () => {
    expect(printPlan({ levels: [], format: DEFAULT_FORMAT }).sheets).toEqual(
      [],
    );
  });
});

describe('sheetEdges', () => {
  it('leva só as ligações que passam pela folha, e a cortada vai nas duas', () => {
    const { sheets } = printPlan({
      levels: [measuredLevel(tallLevel())],
      format: DEFAULT_FORMAT,
    });

    const [first, second] = sheets.map((sheet) =>
      sheetEdges(sheet).map((edge) => edge.id),
    );

    expect(first).toEqual(['start-out-review', 'review-out-approve']);
    expect(second).toEqual(['review-out-approve', 'late-out-end']);
  });
});

describe('sheetNodes', () => {
  it('leva os blocos da folha, a ponta da ligação que veio de outra e a dona da exceção', () => {
    const { sheets } = printPlan({
      levels: [measuredLevel(tallLevel())],
      format: DEFAULT_FORMAT,
    });
    const [first, second] = sheets.map((sheet) =>
      sheetNodes(sheet).map((node) => node.id),
    );

    expect(first).toEqual(['start', 'review', 'approve']);
    expect(second).toEqual(['review', 'approve', 'late', 'end']);
  });

  it('acrescenta a etapa dona quando só a exceção cai na folha', () => {
    const [sheet] = printPlan({
      levels: [measuredLevel(tallLevel())],
      format: DEFAULT_FORMAT,
    }).sheets;

    const nodes = sheetNodes({ ...sheet, blockIds: ['late'], edgeIds: [] });

    expect(nodes.map((node) => node.id)).toEqual(['approve', 'late']);
  });
});
