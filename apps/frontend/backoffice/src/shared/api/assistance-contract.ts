/** Os tipos do contrato do serviço `assistance` (`apps/backend/assistance/openapi/openapi.yaml`). */
export const ASSISTANCE_PROVIDERS = ['anthropic', 'openai'] as const;

export type AssistanceProvider = (typeof ASSISTANCE_PROVIDERS)[number];

/** O teto e o gasto do mês, em milionésimos de dólar; o serviço só os manda a quem administra o espaço. */
export interface AssistanceSpend {
  readonly limitMicrosUsd: number;
  /** O gasto somado ao reservado pelos pedidos em andamento. */
  readonly committedMicrosUsd: number;
  /** `aaaa-mm`, em UTC. */
  readonly month: string;
}

export interface AssistanceSettings {
  readonly enabled: boolean;
  readonly provider?: AssistanceProvider;
  /** Ausente para quem não administra o espaço e quando o serviço não conseguiu ler o gasto. */
  readonly spend?: AssistanceSpend;
  /** A revisão do `ETag`; 0 é a configuração nunca gravada. */
  readonly revision: number;
}

export const SUGGESTION_STATUSES = [
  'pending',
  'ready',
  'failed',
  'cancelled',
  'expired',
] as const;

export type SuggestionStatus = (typeof SUGGESTION_STATUSES)[number];

/** A etapa do pedido ainda sem desfecho, como o consumidor a grava. */
export const SUGGESTION_STAGES = [
  'queued',
  'reading',
  'consulting',
  'assembling',
  'checking',
] as const;

export type SuggestionStage = (typeof SUGGESTION_STAGES)[number];

export const PART_KINDS = [
  'understanding',
  'operation',
  'question',
  'revision',
  'example',
  'explanation',
] as const;

export type SuggestionPartKind = (typeof PART_KINDS)[number];

export const SUGGESTION_OPERATION_TYPES = [
  'addStep',
  'insertStep',
  'addBranch',
  'addField',
  'connect',
  'setBranchComparison',
  'setFieldRule',
  'setDefaultBranch',
  'setAssignee',
  'setDeadline',
  'setOutcome',
  'setActivity',
  'setActivityInput',
  'renameStep',
  'disconnect',
  'reconnect',
  'removeStep',
] as const;

export type SuggestionOperationType =
  (typeof SUGGESTION_OPERATION_TYPES)[number];

/** Os blocos que uma proposta cria; `merge` é a Convergência. */
export const SUGGESTION_STEP_KINDS = [
  'start',
  'human-task',
  'decision',
  'approval',
  'merge',
  'end',
  'automated-task',
] as const;

export type SuggestionStepKind = (typeof SUGGESTION_STEP_KINDS)[number];

/** WHY: o serviço manda todos os campos, e os que a operação não usa vêm vazios; `id`, `nodeId` e `targetId` novos são temporários. */
export interface SuggestionOperation {
  readonly type: SuggestionOperationType;
  readonly id: string;
  readonly nodeId: string;
  readonly port: string;
  readonly targetId: string;
  readonly edgeId: string;
  readonly branchId: string;
  readonly fieldId: string;
  readonly kind: string;
  readonly label: string;
  readonly source: string;
  readonly fieldType: string;
  readonly key: string;
  readonly required: boolean;
  readonly options: readonly string[];
  readonly dataNodeId: string;
  readonly dataKey: string;
  readonly operator: string;
  readonly value: string;
  readonly assignee: string;
}

export interface SuggestionQuestion {
  readonly question: string;
  readonly options: readonly string[];
  readonly nodeId: string;
}

/** O que a tela de descrição lê de `content`; cada lista traz no máximo um item. */
export interface SuggestionPartContent {
  readonly operations: readonly SuggestionOperation[];
  readonly openQuestions: readonly SuggestionQuestion[];
}

export interface SuggestionPart {
  /** Cresce sem buraco por sugestão, a partir de 1. */
  readonly seq: number;
  readonly kind: SuggestionPartKind;
  readonly understanding: string;
  readonly sourceExcerpt: string;
  /** O `seq` da parte que esta substitui; 0 quando não substitui nenhuma. */
  readonly replaces: number;
  readonly reason: string;
  readonly explained: boolean;
  /** A proposta desta parte, no formato do contrato da sugestão; quem a lê é o editor (#278). */
  readonly content: Readonly<Record<string, unknown>>;
}

/** O dado que a condição proposta lê de um bloco que pode não ter rodado no caminho até a decisão. */
export interface UnguaranteedData {
  /** A decisão. */
  readonly nodeId: string;
  readonly branchId: string;
  readonly dataNodeId: string;
  readonly dataKey: string;
}

/** O que o painel lê de `proposal`, a proposta conferida. */
export interface ProposedExampleValue {
  readonly nodeId: string;
  readonly dataKey: string;
  readonly value: string;
}

export interface ProposedExample {
  readonly values: readonly ProposedExampleValue[];
  readonly expectedBranchId?: string;
}

export interface SuggestionProposal {
  readonly unguaranteedData?: readonly UnguaranteedData[];
  readonly examples?: readonly ProposedExample[];
}

export interface SuggestionData {
  readonly id: string;
  readonly status: SuggestionStatus;
  readonly partial: boolean;
  readonly failure?: string;
  /** O dado que a proposta citou e que não existe, na falha `unknown_data`. */
  readonly unknownData?: string;
  /** Verdadeiro quando quem respondeu foi o adaptador determinístico. */
  readonly testAnswer: boolean;
  readonly stage?: SuggestionStage;
  /** O nome da ferramenta de leitura em curso, na etapa `consulting`. */
  readonly stageTool?: string;
  /** Cresce a cada parte, troca de etapa e desfecho. */
  readonly revision?: number;
  /** O instante, no relógio do servidor, em que o pedido vence. */
  readonly deadline?: string;
  readonly parts: readonly SuggestionPart[];
  readonly proposal?: SuggestionProposal;
}

export interface SuggestionState {
  readonly id: string;
  readonly status: SuggestionStatus;
}

export type SuggestionIntent =
  | 'describeProcess'
  | 'changeProcess'
  | 'editBranch'
  | 'editField'
  | 'editDeadline'
  | 'fillField';

/** O campo de tarefa que o `fillField` pede para preencher. */
export interface FillFieldTarget {
  readonly taskId: string;
  readonly fieldId: string;
}

export interface SuggestionAnswer {
  readonly question: string;
  readonly answer: string;
}

export interface SuggestionBase {
  /** Ausente só no `fillField`, que não lê rascunho. */
  readonly processId?: string;
  readonly draftRevision: number;
  readonly editorChange: number;
  readonly levelPath: readonly string[];
}

export interface SuggestionSelection {
  readonly nodeId?: string;
  readonly branchId?: string;
  readonly fieldId?: string;
}

export interface SuggestionRequest {
  readonly intent: SuggestionIntent;
  readonly text: string;
  readonly answers: readonly SuggestionAnswer[];
  readonly base: SuggestionBase;
  readonly selection?: SuggestionSelection;
  readonly target?: FillFieldTarget;
  /** O rascunho em edição, na forma que o `process` grava; só vai quando há edição não salva. */
  readonly document?: object;
}

export const SUGGESTION_RESOLUTIONS = [
  'applied',
  'partial',
  'discarded',
  'obsolete',
] as const;

export type SuggestionResolution = (typeof SUGGESTION_RESOLUTIONS)[number];

export interface ValidationTally {
  readonly errors: number;
  readonly warnings: number;
}

export interface SuggestionResolutionBody {
  readonly resolution: SuggestionResolution;
  /** Ausente quando nada foi validado (`discarded` e `obsolete`). */
  readonly validation?: ValidationTally;
}

/** O `code` do 409 de um desfecho diferente do já registrado. */
export const RESOLUTION_CONFLICT_CODE = 'resolution_conflict';

/** O `code` do 422 de uma regra escrita à mão, que a assistência não altera. */
export const ADVANCED_EXPRESSION_CODE = 'advanced_expression';

/** O `failure` de uma sugestão cuja regra a linguagem de expressão recusa. */
export const OUT_OF_DIALECT_FAILURE = 'out_of_dialect';
