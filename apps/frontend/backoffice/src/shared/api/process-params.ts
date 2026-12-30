import type { InWorkspace } from './board-routes';
import type {
  ProcessDocumentPayload,
  ProcessDraft,
  ValidationIssue,
  VersionSummary,
} from './process-contract';
import type { SimulationBody } from './process-simulation-contract';

export interface OnProcess extends InWorkspace {
  readonly processId: string;
}

export interface OnVersion extends OnProcess {
  readonly version: number;
}

export interface ProcessesListing extends InWorkspace {
  /** Os arquivados ou os que estão em uso; a lista não mistura os dois. */
  readonly archived: boolean;
  readonly cursor?: string;
}

export interface ProcessCreation extends InWorkspace {
  readonly name: string;
  readonly description?: string;
  /** O desenho com que o processo nasce; vira a primeira revisão do rascunho. */
  readonly document: ProcessDocumentPayload;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

/** Mudança de nome ou de descrição, feita sobre a revisão da definição lida (`If-Match`). */
export interface ProcessChange extends OnProcess {
  readonly name?: string;
  readonly description?: string;
  readonly revision: number;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

/** Arquivar ou restaurar, feito sobre a revisão da definição lida (`If-Match`). */
export interface ProcessTransition extends OnProcess {
  readonly revision: number;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

export interface VersionDeactivation extends OnVersion {
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

export interface ProcessDuplication extends OnProcess {
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

export interface DraftWriting extends OnProcess {
  readonly document: ProcessDocumentPayload;
  /** O id da revisão que a pessoa leu, enviado em `If-Match`. */
  readonly revisionId: string;
  /** A chave da intenção, a mesma em cada nova tentativa. */
  readonly idempotencyKey: string;
}

/** O resultado de gravar o rascunho: gravado, ou recusado porque a revisão lida já não é a corrente. */
export type DraftWrite =
  | { readonly kind: 'saved'; readonly draft: ProcessDraft }
  | { readonly kind: 'stale'; readonly current: ProcessDraft };

export interface DocumentCheck extends OnProcess {
  /** O grafo em edição, que pode ser diferente do rascunho gravado. */
  readonly document: ProcessDocumentPayload;
}

/** A simulação do desenho em edição, com os dados de exemplo e as respostas dadas até aqui. */
export interface SimulationRun extends OnProcess, SimulationBody {}

export interface RevisionsComparing extends OnProcess {
  /** `draft` ou o número de uma versão. */
  readonly from: string;
  readonly to: string;
}

export interface VersionPublication extends OnProcess {
  /** O id da revisão do rascunho que vira versão, enviado em `If-Match`. */
  readonly revisionId: string;
  readonly idempotencyKey: string;
}

/** O resultado de publicar: a versão gravada, ou o grafo recusado com os problemas dele. */
export type Publication =
  | { readonly kind: 'published'; readonly version: VersionSummary }
  | {
      readonly kind: 'invalid-graph';
      readonly issues: readonly ValidationIssue[];
    };
