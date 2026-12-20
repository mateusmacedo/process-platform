import {
  MIGRATION_BATCH_LIMIT,
  type MigrationEntry,
} from '@/shared/api/migration-contract';

export function migratableRunIds(entries: readonly MigrationEntry[]): string[] {
  return entries
    .filter((entry) => entry.verdict === 'migratable')
    .map((entry) => entry.runId);
}

export function toggleRunSelection(
  selected: readonly string[],
  runId: string,
): readonly string[] {
  return selected.includes(runId)
    ? selected.filter((selectedId) => selectedId !== runId)
    : [...selected, runId];
}

/** "1 execução" ou "n execuções", para o texto de tela concordar com a quantidade. */
export function runsLabel(count: number): string {
  return count === 1 ? '1 execução' : `${count} execuções`;
}

/** WHY: o `run` aceita no máximo `MIGRATION_BATCH_LIMIT` execuções por lote; a tela bloqueia antes de chegar lá. */
export function exceedsBatchLimit(count: number): boolean {
  return count > MIGRATION_BATCH_LIMIT;
}

/** WHY: o título de cada cartão é uma leitura ao `board`, então a tabela mostra uma página por vez. */
export const REPORT_PAGE_SIZE = 25;

export function reportPageCount(total: number): number {
  return Math.max(1, Math.ceil(total / REPORT_PAGE_SIZE));
}

export function entriesOfPage(
  entries: readonly MigrationEntry[],
  page: number,
): readonly MigrationEntry[] {
  const start = page * REPORT_PAGE_SIZE;
  return entries.slice(start, start + REPORT_PAGE_SIZE);
}
