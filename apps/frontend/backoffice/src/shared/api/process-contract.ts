import type { UnknownRecord } from '@/shared/process/stored-values';

/**
 * O documento do editor como o painel o grava (versão 2, com a apresentação). O serviço o guarda inteiro e lê dele o
 * grafo; quem o entende é o editor.
 */
export type ProcessDocumentPayload = UnknownRecord;

/** Uma revisão do rascunho: o id (o `ETag` do rascunho) e o número, a partir de 1. */
export interface RevisionRef {
  readonly id: string;
  readonly number: number;
}

/** O processo como a lista e as rotas de definição o devolvem. */
export interface ProcessSummary {
  readonly id: string;
  readonly name: string;
  readonly description: string | null;
  readonly archived: boolean;
  readonly draftRevision: RevisionRef;
  /** Número da última versão publicada; `null` enquanto o processo não foi publicado. */
  readonly lastVersion: number | null;
  /** Quando o processo mudou pela última vez (ISO 8601). */
  readonly updatedAt: string;
  /** Revisão da definição (nome, descrição e arquivamento) que o `If-Match` das mudanças confere. */
  readonly revision: number;
}

export interface DraftRevision extends RevisionRef {
  readonly author: string;
  /** Quando a revisão foi gravada (ISO 8601). */
  readonly at: string;
}

/** A revisão corrente do rascunho e o documento dela. */
export interface ProcessDraft {
  readonly revision: DraftRevision;
  readonly document: ProcessDocumentPayload;
}

export interface RevisionSummary extends DraftRevision {
  readonly hash: string;
  /** O número da revisão que esta trouxe de volta. */
  readonly restoredFrom?: number;
}

export type PortDirection = 'in' | 'out';

export interface NodePort {
  readonly id: string;
  readonly direction: PortDirection;
}

export interface NodeField {
  readonly name: string;
  readonly type: string;
  readonly required: boolean;
}

/** De que lado de um fluxo de mensagem o tipo de nó pode ficar (BPMN, Table 7.4). */
export type MessageFlowSide = 'none' | 'source' | 'target' | 'both';

export const MESSAGE_FLOW_SIDES: readonly MessageFlowSide[] = [
  'none',
  'source',
  'target',
  'both',
];

/** Um tipo de nó do catálogo do serviço, com as portas e os campos de configuração. */
export interface NodeType {
  readonly kind: string;
  /** Quantas ligações a entrada aceita; `null` sem limite. */
  readonly inputLimit: number | null;
  readonly outputMode: string;
  /** Quantas ligações cada ponto de saída aceita; `null` sem limite. O serviço de antes desse campo não o traz. */
  readonly outputLimit?: number | null;
  readonly ports: readonly NodePort[];
  readonly fields: readonly NodeField[];
  /** Os tipos de definição de evento que o nó aceita; vazio no que não lança nem captura definição. */
  readonly eventDefinitionTypes: readonly string[];
  /** Sem ele, o nó não se liga a fluxo de mensagem. */
  readonly messageFlowSide?: MessageFlowSide;
}

export type IssueSeverity = 'error' | 'warning';

/** Um problema do grafo, preso a um nó, uma ligação, uma raia ou um item. */
export interface ValidationIssue {
  /** Identifica o problema na tela: `<código>:<nodeId>:<itemId>`, sem o que não se aplica. */
  readonly key: string;
  readonly code: string;
  readonly severity: IssueSeverity;
  readonly nodeId?: string;
  readonly edgeId?: string;
  readonly laneId?: string;
  readonly itemId?: string;
  readonly field?: string;
  readonly message: string;
}

/** Os problemas de dentro de um subprocesso, pelo caminho dos ids de nó até ele a partir do desenho principal. */
export interface LevelIssues {
  readonly path: readonly string[];
  readonly issues: readonly ValidationIssue[];
}

/** O que a validação devolve: os problemas do desenho principal e, por subprocesso, os de dentro dele. */
export interface ValidationResult {
  readonly issues: readonly ValidationIssue[];
  readonly levels: readonly LevelIssues[];
}

export interface ChangedItem {
  readonly id: string;
  readonly fields: readonly string[];
}

export interface ItemChanges {
  readonly added: readonly string[];
  readonly removed: readonly string[];
  readonly changed: readonly ChangedItem[];
}

/** Uma definição do processo que mudou: o nome é o do erro, ou o id nas demais. */
export interface ChangedDeclaration {
  readonly declarationId: string;
  readonly name: string;
  /** O que ela é, em PT-BR, como o serviço informa. */
  readonly kindLabel: string;
}

export interface DeclarationChanges {
  readonly added: readonly ChangedDeclaration[];
  readonly removed: readonly ChangedDeclaration[];
  readonly changed: readonly ChangedDeclaration[];
}

/** O que mudou entre dois lados da comparação: `draft` ou o número de uma versão. */
export interface RevisionComparison {
  readonly from: string;
  readonly to: string;
  readonly nodes: ItemChanges;
  readonly edges: ItemChanges;
  /** As definições do processo que mudaram; sem o campo, nenhuma. */
  readonly declarations?: DeclarationChanges;
}

/** Resumo de uma versão publicada, que não muda depois de publicada. */
export interface VersionSummary {
  readonly number: number;
  readonly hash: string;
  /** Id da revisão do rascunho que virou esta versão. */
  readonly sourceRevision: string;
  readonly author: string;
  /** Quando foi publicada (ISO 8601). */
  readonly at: string;
  /** Fora de novos inícios quando `false`. */
  readonly active: boolean;
}

/** A operação de serviço que vale num bloco da versão, e se a pessoa a escolheu. */
export interface OperationInUse {
  /** Os ids dos subprocessos até o nível do bloco; vazio no processo principal. */
  readonly path: readonly string[];
  readonly nodeId: string;
  /** A definição de evento que tem a operação; `null` quando ela é do próprio bloco. */
  readonly definitionId: string | null;
  readonly interfaceRef: string;
  readonly operationRef: string;
  /** Falso quando ninguém escolheu, e vale a operação embutida. */
  readonly chosen: boolean;
}

/** Uma versão publicada com o grafo exato dela. */
export interface ProcessVersionRead {
  readonly version: VersionSummary;
  readonly document: ProcessDocumentPayload;
  readonly operations: readonly OperationInUse[];
}
