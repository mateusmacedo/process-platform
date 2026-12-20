/** Veredito da análise por execução, como o `run` o devolve. */
export type MigrationVerdict = 'migratable' | 'not_migratable';

/** Estado da análise: `RUNNING` enquanto o `run` ainda lê as execuções, `DONE` quando o relatório está completo e `FAILED` quando a leitura não terminou. */
export type MigrationAnalysisStatus = 'RUNNING' | 'DONE' | 'FAILED';

export type MigrationBatchItemStatus =
  | 'PENDING'
  | 'IN_PROGRESS'
  | 'DONE'
  | 'FAILED'
  | 'CANCELLED';

/** Plano de migração de um processo: da versão de origem para a de destino, com o mapa de nós. */
export interface MigrationPlan {
  readonly id: string;
  readonly processId: string;
  readonly fromVersion: number;
  readonly toVersion: number;
  /** Nó da origem para o nó do destino. */
  readonly nodeMap: Readonly<Record<string, string>>;
  readonly revision: number;
}

export interface MigrationEntry {
  readonly runId: string;
  readonly verdict: MigrationVerdict;
  /**
   * Em uma que não migra, os códigos estáveis dos bloqueios (`MigrationBlock`); em uma migrável, os avisos como o `run`
   * os escreve, já em PT-BR (não há código para eles).
   */
  readonly reasons: readonly string[];
  /** O cartão da execução, para ligar a linha ao quadro; `null` quando o `run` não o informa. */
  readonly cardId: string | null;
  /** A etapa em que a execução espera; `null` quando não há uma etapa de espera. */
  readonly stepRef: string | null;
}

export interface MigrationAnalysis {
  readonly id: string;
  readonly planId: string;
  readonly status: MigrationAnalysisStatus;
  readonly entries: readonly MigrationEntry[];
  /** O motivo da falha ou o aviso do corte (um lote grande demais); `null` quando não há nota. */
  readonly note: string | null;
}

export interface MigrationBatchItem {
  readonly runId: string;
  readonly status: MigrationBatchItemStatus;
  readonly reason: string | null;
  /** A execução nova criada pela migração, quando o item chegou a migrar; `null` antes disso. */
  readonly newRunId: string | null;
}

export interface MigrationBatchReport {
  readonly done: number;
  readonly failed: number;
  readonly cancelled: number;
  readonly pending: number;
  readonly inProgress: number;
}

export interface MigrationBatch {
  readonly id: string;
  readonly planId: string;
  /** A análise de onde o lote saiu; `null` quando o `run` não a informa. */
  readonly analysisId: string | null;
  readonly cancelled: boolean;
  readonly items: readonly MigrationBatchItem[];
  readonly report: MigrationBatchReport;
}

type Json = Readonly<Record<string, unknown>>;

/** O teto de execuções por lote, o mesmo `maxItems` do `BatchBody` no OpenAPI do `run`. */
export const MIGRATION_BATCH_LIMIT = 75;

const VERDICTS: readonly string[] = ['migratable', 'not_migratable'];
const ANALYSIS_STATUSES: readonly string[] = ['RUNNING', 'DONE', 'FAILED'];
const BATCH_ITEM_STATUSES: readonly string[] = [
  'PENDING',
  'IN_PROGRESS',
  'DONE',
  'FAILED',
  'CANCELLED',
];

function isJson(value: unknown): value is Json {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function textOf(value: unknown): string | null {
  return typeof value === 'string' ? value : null;
}

function countOf(value: unknown): number | null {
  return typeof value === 'number' && Number.isSafeInteger(value) && value >= 0
    ? value
    : null;
}

function oneOf(value: unknown, allowed: readonly string[]): string | null {
  return typeof value === 'string' && allowed.includes(value) ? value : null;
}

function textsOf(value: unknown): readonly string[] | null {
  if (
    !Array.isArray(value) ||
    !value.every((item) => typeof item === 'string')
  ) {
    return null;
  }
  return value;
}

function nodeMapOf(value: unknown): Readonly<Record<string, string>> | null {
  if (!isJson(value)) {
    return null;
  }
  const entries = Object.entries(value);
  if (!entries.every(([, target]) => typeof target === 'string')) {
    return null;
  }
  return Object.fromEntries(entries) as Readonly<Record<string, string>>;
}

/** O plano como o `run` o devolve; `null` quando o corpo não segue o contrato. */
export function readMigrationPlan(body: unknown): MigrationPlan | null {
  if (!isJson(body)) {
    return null;
  }
  const id = textOf(body.id);
  const processId = textOf(body.processId);
  const fromVersion = countOf(body.fromVersion);
  const toVersion = countOf(body.toVersion);
  const nodeMap = nodeMapOf(body.nodeMap);
  const revision = countOf(body.revision);
  if (
    id === null ||
    processId === null ||
    fromVersion === null ||
    toVersion === null ||
    nodeMap === null ||
    revision === null
  ) {
    return null;
  }
  return { id, processId, fromVersion, toVersion, nodeMap, revision };
}

function entryOf(value: unknown): MigrationEntry | null {
  if (!isJson(value)) {
    return null;
  }
  const runId = textOf(value.runId);
  const verdict = oneOf(value.verdict, VERDICTS) as MigrationVerdict | null;
  const reasons = textsOf(value.reasons ?? []);
  if (runId === null || verdict === null || reasons === null) {
    return null;
  }
  return {
    runId,
    verdict,
    reasons,
    cardId: textOf(value.cardId),
    stepRef: textOf(value.stepRef),
  };
}

/** A análise com as execuções; `null` quando o corpo não segue o contrato. */
export function readMigrationAnalysis(body: unknown): MigrationAnalysis | null {
  if (!isJson(body) || !Array.isArray(body.entries)) {
    return null;
  }
  const id = textOf(body.id);
  const planId = textOf(body.planId);
  const status = oneOf(
    body.status,
    ANALYSIS_STATUSES,
  ) as MigrationAnalysisStatus | null;
  const entries = body.entries.map(entryOf);
  if (
    id === null ||
    planId === null ||
    status === null ||
    entries.includes(null)
  ) {
    return null;
  }
  return {
    id,
    planId,
    status,
    entries: entries as readonly MigrationEntry[],
    note: textOf(body.note),
  };
}

function itemOf(value: unknown): MigrationBatchItem | null {
  if (!isJson(value)) {
    return null;
  }
  const runId = textOf(value.runId);
  const status = oneOf(
    value.status,
    BATCH_ITEM_STATUSES,
  ) as MigrationBatchItemStatus | null;
  if (runId === null || status === null) {
    return null;
  }
  return {
    runId,
    status,
    reason: textOf(value.reason),
    newRunId: textOf(value.newRunId),
  };
}

function reportOf(value: unknown): MigrationBatchReport | null {
  if (!isJson(value)) {
    return null;
  }
  const done = countOf(value.done);
  const failed = countOf(value.failed);
  const cancelled = countOf(value.cancelled);
  const pending = countOf(value.pending);
  const inProgress = countOf(value.inProgress);
  if (
    done === null ||
    failed === null ||
    cancelled === null ||
    pending === null ||
    inProgress === null
  ) {
    return null;
  }
  return { done, failed, cancelled, pending, inProgress };
}

/** O lote com o estado de cada item e o relatório; `null` quando o corpo não segue o contrato. */
export function readMigrationBatch(body: unknown): MigrationBatch | null {
  if (!isJson(body) || !Array.isArray(body.items)) {
    return null;
  }
  const id = textOf(body.id);
  const planId = textOf(body.planId);
  const items = body.items.map(itemOf);
  const report = reportOf(body.report);
  if (
    id === null ||
    planId === null ||
    typeof body.cancelled !== 'boolean' ||
    items.includes(null) ||
    report === null
  ) {
    return null;
  }
  return {
    id,
    planId,
    analysisId: textOf(body.analysisId),
    cancelled: body.cancelled,
    items: items as readonly MigrationBatchItem[],
    report,
  };
}
