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

export interface SuggestionData {
  readonly id: string;
  readonly status: SuggestionStatus;
  readonly partial: boolean;
  readonly failure?: string;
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
}

export interface SuggestionState {
  readonly id: string;
  readonly status: SuggestionStatus;
}

export type SuggestionIntent = 'describeProcess' | 'editBranch' | 'editField';

export interface SuggestionAnswer {
  readonly question: string;
  readonly answer: string;
}

export interface SuggestionBase {
  readonly processId: string;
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
}
