import type { FieldValues } from '@/shared/process/fields';

/** O que a pessoa espera que a regra faça com um caso. */
export type ExpectedResult =
  | { readonly kind: 'branch'; readonly branchId: string }
  | { readonly kind: 'person' }
  | { readonly kind: 'refused' };

/** O que a simulação de um caso deu. */
export type CaseOutcome =
  | { readonly kind: 'branch'; readonly branchId: string }
  | { readonly kind: 'person' }
  | { readonly kind: 'refused'; readonly messages: readonly string[] }
  | { readonly kind: 'limit' }
  | { readonly kind: 'failure'; readonly message: string };

export interface ExpectationRow {
  readonly id: string;
  readonly name: string;
  /** O preenchimento de cada bloco, pelo id dele. */
  readonly values: Readonly<Record<string, FieldValues>>;
  readonly expected: ExpectedResult | null;
  /** O caso roda sobre o desenho com o dado trocado por um que não existe. */
  readonly brokenData?: true;
}

export type Verdict = 'as-expected' | 'divergence' | 'no-expectation';

export interface VerdictParams {
  readonly expected: ExpectedResult | null;
  readonly outcome: CaseOutcome;
}

export function verdictOf({ expected, outcome }: VerdictParams): Verdict {
  if (expected === null) {
    return 'no-expectation';
  }
  const sameBranch =
    expected.kind !== 'branch' ||
    (outcome.kind === 'branch' && outcome.branchId === expected.branchId);
  return expected.kind === outcome.kind && sameBranch
    ? 'as-expected'
    : 'divergence';
}

function pathOf(outcome: CaseOutcome): string {
  return outcome.kind === 'branch'
    ? `branch:${outcome.branchId}`
    : outcome.kind;
}

export interface ChangedRowsParams {
  readonly before: ReadonlyMap<string, CaseOutcome>;
  readonly after: ReadonlyMap<string, CaseOutcome>;
}

/** As linhas cujo percurso muda entre os dois desenhos. */
export function changedRows({ before, after }: ChangedRowsParams): string[] {
  const changed: string[] = [];
  for (const [rowId, outcome] of after) {
    const earlier = before.get(rowId);
    if (earlier !== undefined && pathOf(earlier) !== pathOf(outcome)) {
      changed.push(rowId);
    }
  }
  return changed;
}

export interface MeasuredAt {
  readonly editorChange: number;
  /** Os subprocessos até o nível aberto, separados por `/`. */
  readonly levelKey: string;
}

export interface StaleParams {
  readonly measured: MeasuredAt;
  readonly current: MeasuredAt;
}

export function isStale({ measured, current }: StaleParams): boolean {
  return (
    measured.editorChange !== current.editorChange ||
    measured.levelKey !== current.levelKey
  );
}
