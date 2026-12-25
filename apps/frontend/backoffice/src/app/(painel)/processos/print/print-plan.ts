import type { ProcessEdge, ProcessNode } from '../process-graph';
import type { LevelMeasure } from './measure-level';
import { type PageBreak, pageBreaks } from './page-breaks';
import type { PrintLevel } from './print-levels';
import { type PrintSheet, sheetsOf } from './print-pages';
import type { SheetFormat } from './print-paper';

/** O teto de folhas de uma impressão: cada folha é uma cópia do diagrama, e centenas delas travam o navegador. */
export const MAX_SHEETS = 60;

/** Um nível escolhido e já medido. */
export interface MeasuredLevel {
  readonly level: PrintLevel;
  readonly measure: LevelMeasure;
}

/** Uma folha com tudo o que ela desenha. */
export interface PlannedSheet extends PrintSheet {
  readonly source: MeasuredLevel;
  readonly breaks: readonly PageBreak[];
}

/** A impressão pronta: as folhas, na ordem, e o papel delas. */
export interface PrintPlan {
  readonly sheets: readonly PlannedSheet[];
  readonly format: SheetFormat;
}

export interface PrintPlanParams {
  readonly levels: readonly MeasuredLevel[];
  readonly format: SheetFormat;
}

/** Divide os níveis em folhas e dá a cada uma os símbolos das ligações que ela corta. */
export function printPlan({ levels, format }: PrintPlanParams): PrintPlan {
  const measures = levels.map(({ measure }) => measure);
  const sheets = sheetsOf({ levels: measures, format });
  const breaks = pageBreaks({ sheets, levels: measures });
  const planned: PlannedSheet[] = [];
  for (const source of levels) {
    for (const sheet of sheets) {
      if (sheet.levelKey === source.level.key) {
        const own = breaks.filter(
          (pageBreak) => pageBreak.sheet === sheet.number,
        );
        planned.push({ ...sheet, source, breaks: own });
      }
    }
  }
  return { sheets: planned, format };
}

/** As ligações que passam pela folha. */
export function sheetEdges({
  source,
  edgeIds,
}: Pick<PlannedSheet, 'source' | 'edgeIds'>): ProcessEdge[] {
  const passing = new Set(edgeIds);
  return source.measure.edges.filter((edge) => passing.has(edge.id));
}

/**
 * Os blocos que a cópia da folha precisa ter: os que aparecem nela, as pontas das ligações que passam por ela e as
 * etapas donas das exceções.
 *
 * WHY: sem a ponta que ficou na outra folha, o React Flow não desenha a ligação; com todos os blocos do nível em cada
 * folha, um processo grande ficaria lento.
 */
export function sheetNodes({
  source,
  blockIds,
  edgeIds,
}: PlannedSheet): ProcessNode[] {
  const { nodes } = source.measure;
  const drawn = new Set(blockIds);
  for (const edge of sheetEdges({ source, edgeIds })) {
    drawn.add(edge.source);
    drawn.add(edge.target);
  }
  for (const node of nodes) {
    if (drawn.has(node.id) && node.parentId !== undefined) {
      drawn.add(node.parentId);
    }
  }
  return nodes.filter((node) => drawn.has(node.id));
}
