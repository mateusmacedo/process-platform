import type {
  ValidationIssue,
  ValidationResult,
} from '@/shared/api/process-contract';

import type { ProcessIssue } from './model/issues';
import type { ProcessPath } from './model/subprocess';

function toProcessIssue(issue: ValidationIssue): ProcessIssue {
  return {
    key: issue.key,
    message: issue.message,
    severity: issue.severity,
    nodeId: issue.nodeId,
    edgeId: issue.edgeId,
    itemId: issue.itemId,
  };
}

function samePath(left: ProcessPath, right: ProcessPath): boolean {
  return (
    left.length === right.length &&
    left.every((nodeId, index) => nodeId === right[index])
  );
}

export interface IssuesAtParams {
  readonly result: ValidationResult;
  /** O nível aberto no editor: vazio no desenho principal, ou os ids dos subprocessos até o aberto. */
  readonly path: ProcessPath;
}

/** Os problemas do nível aberto: os do desenho principal, ou os do subprocesso que o caminho aponta. */
export function issuesAt(params: IssuesAtParams): readonly ProcessIssue[] {
  const { result, path } = params;
  if (path.length === 0) {
    return result.issues.map(toProcessIssue);
  }
  const level = result.levels.find((candidate) =>
    samePath(candidate.path, path),
  );
  return level === undefined ? [] : level.issues.map(toProcessIssue);
}

/** Quantos erros impedem o processo inteiro: o desenho principal já traz o resumo do que há dentro de cada subprocesso. */
export function processErrorCount(result: ValidationResult): number {
  return result.issues.filter((issue) => issue.severity === 'error').length;
}
