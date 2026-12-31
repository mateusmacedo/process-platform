export const STATEMENT_KINDS = [
  'card',
  'start',
  'decision',
  'step_completed',
  'waiting',
  'closing',
] as const;

export type StatementKind = (typeof STATEMENT_KINDS)[number];

export const REFERENCE_KINDS = [
  'card',
  'run',
  'version',
  'event',
  'activation',
  'task',
] as const;

export const LINKED_RUN_KINDS = ['parent', 'migratedFrom', 'child'] as const;

export const UNREADABLE_SOURCES = ['execution', 'definition', 'tasks'] as const;

export const RULE_MODES = ['automatic', 'manual'] as const;

export interface ExplanationReference {
  readonly kind: (typeof REFERENCE_KINDS)[number];
  readonly id: string;
}

export interface ExplanationExit {
  readonly id: string;
  readonly name: string;
  readonly condition: string | null;
  readonly isDefault: boolean;
}

export interface ExplanationRule {
  readonly mode: (typeof RULE_MODES)[number];
  readonly exits: readonly ExplanationExit[];
}

export interface ExplanationDatum {
  readonly step: string;
  readonly key: string;
  readonly label?: string;
  readonly value?: unknown;
  readonly lastRecord: boolean;
}

export interface ExplanationCandidate {
  readonly kind: string;
  readonly id: string;
}

export interface ExplanationWaiting {
  readonly taskId?: string;
  readonly eligible?: boolean;
  readonly candidates?: readonly ExplanationCandidate[];
  readonly claimedBy?: string;
}

export interface ExplanationCardPlace {
  readonly columnId?: string;
  readonly typeId?: string;
}

/** Uma afirmação tirada dos registros; o painel só a põe em frase. */
export interface ExplanationStatement {
  readonly kind: StatementKind;
  readonly step?: string;
  readonly stepName?: string;
  readonly rule?: ExplanationRule;
  readonly data?: readonly ExplanationDatum[];
  readonly takenExits?: readonly string[];
  readonly note?: string;
  readonly card?: ExplanationCardPlace;
  readonly waiting?: ExplanationWaiting;
  readonly closingCause?: string;
  readonly references: readonly ExplanationReference[];
}

/** O que os registros não dizem, com o texto do servidor. */
export interface ExplanationLimitation {
  readonly code: string;
  readonly text: string;
  readonly step?: string;
  readonly reference?: ExplanationReference;
  readonly source?: (typeof UNREADABLE_SOURCES)[number];
}

export interface ExplanationLinkedRun {
  readonly kind: (typeof LINKED_RUN_KINDS)[number];
  readonly runId: string;
  readonly step?: string;
}

export interface ExplanationUnreadable {
  readonly source: (typeof UNREADABLE_SOURCES)[number];
  readonly permission?: string;
}

export type ExplanationAction =
  | { readonly kind: 'openTask'; readonly taskId: string }
  | {
      readonly kind: 'proposeAdjustment';
      readonly processId: string;
      readonly stepId: string;
    }
  | { readonly kind: 'explainRun'; readonly runId: string };

export interface PathExplanation {
  readonly cardId: string;
  readonly runId?: string;
  readonly processId?: string;
  readonly processVersion?: number;
  readonly generatedAt: string;
  readonly statements: readonly ExplanationStatement[];
  readonly limitations: readonly ExplanationLimitation[];
  readonly linkedRuns: readonly ExplanationLinkedRun[];
  readonly unreadable: readonly ExplanationUnreadable[];
  readonly actions: readonly ExplanationAction[];
}
