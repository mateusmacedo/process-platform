import type { ProcessIssue } from '../model/issues';

export interface BlockIssueParams {
  readonly issues?: readonly ProcessIssue[];
  /** Código do problema, como `subject-expression`. */
  readonly code: string;
  readonly nodeId: string;
}

/** O problema com esse código que a validação apontou no bloco, e não em um item dele. */
export function blockIssue({
  issues,
  code,
  nodeId,
}: BlockIssueParams): ProcessIssue | undefined {
  const key = `${code}:${nodeId}`;
  return issues?.find((issue) => issue.key === key);
}
