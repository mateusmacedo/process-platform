import { describe, expect, it } from 'vitest';
import { MIGRATION_BATCH_LIMIT } from '@/shared/api/migration-contract';
import {
  entriesOfPage,
  exceedsBatchLimit,
  migratableRunIds,
  REPORT_PAGE_SIZE,
  reportPageCount,
  toggleRunSelection,
} from './report-selection';

function entriesOf(total: number) {
  return Array.from({ length: total }, (_, index) => ({
    runId: `run-${index}`,
    verdict: 'migratable' as const,
    reasons: [],
    cardId: null,
    stepRef: null,
  }));
}

describe('reportPageCount', () => {
  it('conta ao menos uma página, mesmo sem execuções', () => {
    expect(reportPageCount(0)).toBe(1);
  });

  it('fecha a página cheia sem criar uma vazia', () => {
    expect(reportPageCount(REPORT_PAGE_SIZE)).toBe(1);
    expect(reportPageCount(REPORT_PAGE_SIZE + 1)).toBe(2);
  });
});

describe('entriesOfPage', () => {
  const entries = entriesOf(REPORT_PAGE_SIZE + 5);

  it('devolve as primeiras execuções na primeira página', () => {
    const page = entriesOfPage(entries, 0);
    expect(page).toHaveLength(REPORT_PAGE_SIZE);
    expect(page[0]?.runId).toBe('run-0');
  });

  it('devolve o resto na última página', () => {
    const page = entriesOfPage(entries, 1);
    expect(page.map((entry) => entry.runId)).toEqual([
      'run-25',
      'run-26',
      'run-27',
      'run-28',
      'run-29',
    ]);
  });
});

describe('migratableRunIds', () => {
  it('devolve só as execuções migráveis', () => {
    const entries = [
      {
        runId: 'run-1',
        verdict: 'migratable',
        reasons: [],
        cardId: null,
        stepRef: null,
      },
      {
        runId: 'run-2',
        verdict: 'not_migratable',
        reasons: ['incident_open'],
        cardId: null,
        stepRef: null,
      },
    ] as const;

    expect(migratableRunIds(entries)).toEqual(['run-1']);
  });
});

describe('toggleRunSelection', () => {
  it('adiciona a execução que não estava marcada', () => {
    expect(toggleRunSelection(['run-1'], 'run-2')).toEqual(['run-1', 'run-2']);
  });

  it('tira a execução que já estava marcada', () => {
    expect(toggleRunSelection(['run-1', 'run-2'], 'run-1')).toEqual(['run-2']);
  });
});

describe('exceedsBatchLimit', () => {
  it('aceita até o teto do lote e bloqueia acima dele', () => {
    expect(exceedsBatchLimit(MIGRATION_BATCH_LIMIT)).toBe(false);
    expect(exceedsBatchLimit(MIGRATION_BATCH_LIMIT + 1)).toBe(true);
  });
});
