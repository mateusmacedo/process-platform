/** Erro impede o processo de fazer sentido; aviso aponta algo que falta para operá-lo. */
export type IssueSeverity = 'error' | 'warning';

/** Problema do processo, preso a um bloco, a uma conexão ou ao processo inteiro. */
export interface ProcessIssue {
  readonly key: string;
  readonly message: string;
  readonly severity: IssueSeverity;
  readonly nodeId?: string;
  readonly edgeId?: string;
  /** Ramo afetado, quando o problema é de um caminho que sai de uma decisão ou abertura. */
  readonly branchId?: string;
  /** Item do bloco ou, sem bloco nem conexão, definição do processo. */
  readonly itemId?: string;
}

/** O problema é de uma definição do processo, e não de um bloco ou conexão. */
export function isDeclarationIssue(issue: ProcessIssue): boolean {
  return (
    issue.nodeId === undefined &&
    issue.edgeId === undefined &&
    issue.itemId !== undefined
  );
}

/** Os problemas de uma definição e dos itens dela, como o campo de uma estrutura (`<id>.<campo>`). */
export function declarationIssues(
  issues: readonly ProcessIssue[],
  id: string,
): readonly ProcessIssue[] {
  return issues.filter(
    (issue) =>
      isDeclarationIssue(issue) &&
      (issue.itemId === id || issue.itemId?.startsWith(`${id}.`)),
  );
}

export interface IssueCount {
  readonly errors: number;
  readonly warnings: number;
}

export function countIssues(issues: readonly ProcessIssue[]): IssueCount {
  let errors = 0;
  let warnings = 0;
  for (const issue of issues) {
    if (issue.severity === 'error') {
      errors += 1;
    } else {
      warnings += 1;
    }
  }
  return { errors, warnings };
}
