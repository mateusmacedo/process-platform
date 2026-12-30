/** O instante de toda gravação do serviço simulado, para o teste não depender do relógio. */
export const FIXED_TIME = '2026-12-01T10:00:00.000Z';

export type JsonObject = Readonly<Record<string, unknown>>;

/** Uma revisão do rascunho, como o serviço a devolve. */
export interface StoredRevision {
  readonly id: string;
  readonly number: number;
  readonly author: string;
  readonly at: string;
  readonly hash: string;
  /** O número da revisão de onde esta voltou. */
  readonly restoredFrom?: number;
}

/** Uma versão publicada: o grafo exato, que não muda depois de publicado. */
export interface StoredVersion {
  readonly number: number;
  readonly hash: string;
  /** O id da revisão do rascunho que virou esta versão. */
  readonly sourceRevision: string;
  readonly author: string;
  readonly at: string;
  active: boolean;
  readonly document: JsonObject;
}

export interface StoredDraft {
  readonly revision: StoredRevision;
  readonly document: JsonObject;
}

export interface StoredProcess {
  readonly id: string;
  name: string;
  description: string | null;
  archived: boolean;
  /** A revisão da definição (nome, descrição e arquivamento), que o `If-Match` das mudanças confere. */
  revision: number;
  draft: StoredDraft;
  readonly revisions: StoredRevision[];
  readonly versions: StoredVersion[];
}

export type IssueSeverity = 'error' | 'warning';

/** Um problema do desenho, no corpo da validação e do `422 invalid_graph`. */
export interface IssueBody {
  /** Como o serviço identifica o problema para a tela: `<código>:<nodeId>:<itemId>`, sem o que não se aplica. */
  readonly key?: string;
  readonly code: string;
  readonly severity: IssueSeverity;
  readonly message: string;
  readonly nodeId?: string;
  readonly edgeId?: string;
  readonly laneId?: string;
  readonly itemId?: string;
  readonly field?: string;
}

/** O corpo de `POST .../validations`: os problemas do desenho e, por subprocesso, os de dentro dele. */
export interface ValidationBody {
  readonly issues: readonly IssueBody[];
  readonly levels: readonly {
    readonly path: readonly string[];
    readonly issues: readonly IssueBody[];
  }[];
}

/** O corpo de `POST .../simulations`, no formato do contrato. */
export type SimulationBody = JsonObject;

/** O pedido de uma simulação: o desenho em edição, por onde ela começa, os dados de exemplo e as respostas da pessoa até aqui. */
export interface SimulationRequest {
  readonly document: JsonObject;
  /** O Início escolhido e o evento que o dispara, com os dados dele; ausente no único Início sem gatilho. */
  readonly start?: JsonObject;
  readonly input?: JsonObject;
  readonly answers?: JsonObject;
}
