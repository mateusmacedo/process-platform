import {
  type CaseOutcome,
  type ExpectedResult,
  verdictOf,
} from './expectation';

const LIMIT_ROW = 'at-limit';

export interface BoundaryParams {
  readonly outcomes: ReadonlyMap<string, CaseOutcome>;
  readonly expected: ReadonlyMap<string, ExpectedResult>;
}

/** O que a rodada diz do limite; `null` quando não há o que medir. */
export function boundaryOf({
  outcomes,
  expected,
}: BoundaryParams): 'matched' | 'diverged' | null {
  const wrong = new Set<string>();
  for (const [rowId, outcome] of outcomes) {
    const wanted = expected.get(rowId) ?? null;
    if (verdictOf({ expected: wanted, outcome }) === 'divergence') {
      wrong.add(rowId);
    }
  }
  if (!expected.has(LIMIT_ROW) || !outcomes.has(LIMIT_ROW)) {
    return null;
  }
  if (wrong.has(LIMIT_ROW)) {
    return 'diverged';
  }
  return wrong.size === 0 ? 'matched' : null;
}
