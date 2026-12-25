import type { Collaboration } from '../model/collaboration';
import type { ProcessIssue } from '../model/issues';

/** Uma mudança na colaboração do processo, que vira um passo do desfazer do editor. */
export interface CollaborationChange {
  readonly update: (collaboration: Collaboration) => Collaboration;
  /** Junta a digitação seguida no mesmo campo num passo só do desfazer. */
  readonly key?: string;
}

export type ChangeCollaboration = (change: CollaborationChange) => void;

/** O que cada parte da aba recebe: a colaboração, os problemas das definições e como mudá-la. */
export interface CollaborationPartProps {
  readonly collaboration: Collaboration;
  readonly issues: readonly ProcessIssue[];
  readonly readOnly: boolean;
  readonly onChange: ChangeCollaboration;
}
