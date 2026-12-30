import { swapCardRun } from '../board-service/run-reactions';
import type {
  ActivationRecord,
  JsonObject,
  RunRecord,
} from '../execution/records';
import type { ExecutionWorld } from '../execution/world';
import { ServiceRefusal } from '../service-refusal';
import type {
  ServiceAnswer,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';

const OK = 200;
const CREATED = 201;
const ACCEPTED = 202;
const BAD_REQUEST = 400;
const NOT_FOUND = 404;
const MIGRATABLE = 'migratable';
const NOT_MIGRATABLE = 'not_migratable';
const MIGRATION_BATCH_LIMIT = 75;

type MigrationRequest = ServiceRequest<ExecutionWorld>;

type ItemStatus = 'PENDING' | 'IN_PROGRESS' | 'DONE' | 'FAILED' | 'CANCELLED';

interface PlanState {
  readonly id: string;
  readonly processId: string;
  readonly fromVersion: number;
  readonly toVersion: number;
  nodeMap: Readonly<Record<string, string>>;
  revision: number;
}

interface EntryState {
  readonly runId: string;
  readonly cardId: string;
  readonly stepRef: string;
  readonly verdict: string;
  readonly reasons: readonly string[];
}

interface AnalysisState {
  readonly id: string;
  readonly planId: string;
  readonly entries: readonly EntryState[];
}

interface ItemState {
  readonly runId: string;
  status: ItemStatus;
  reason: string | null;
  newRunId: string | null;
}

interface BatchState {
  readonly id: string;
  readonly planId: string;
  readonly analysisId: string;
  cancelled: boolean;
  readonly items: ItemState[];
}

interface MigrationState {
  readonly plans: Map<string, PlanState>;
  readonly analyses: Map<string, AnalysisState>;
  readonly batches: Map<string, BatchState>;
  sequence: number;
}

/** WHY: o estado da migração vive ao lado do estado do motor, por teste: outro teste começa com um mundo vazio. */
const STATES = new WeakMap<ExecutionWorld, MigrationState>();

function stateOf(world: ExecutionWorld): MigrationState {
  const existing = STATES.get(world);
  if (existing !== undefined) {
    return existing;
  }
  const created: MigrationState = {
    plans: new Map(),
    analyses: new Map(),
    batches: new Map(),
    sequence: 0,
  };
  STATES.set(world, created);
  return created;
}

function nextId(state: MigrationState, prefix: string): string {
  state.sequence += 1;
  return `${prefix}-${state.sequence}`;
}

function invalidInput(message: string): ServiceRefusal {
  return new ServiceRefusal({
    status: BAD_REQUEST,
    code: 'invalid_input',
    message,
  });
}

function planOf(state: MigrationState, planId: string): PlanState {
  const plan = state.plans.get(planId);
  if (plan === undefined) {
    throw new ServiceRefusal({
      status: NOT_FOUND,
      code: 'not_found',
      message: 'O plano de migração não existe.',
    });
  }
  return plan;
}

function planView(plan: PlanState): JsonObject {
  return {
    id: plan.id,
    processId: plan.processId,
    fromVersion: plan.fromVersion,
    toVersion: plan.toVersion,
    nodeMap: { ...plan.nodeMap },
    revision: plan.revision,
  };
}

/**
 * Os motivos que impedem a migração de uma execução. A regra é a do `run` (`MigrationBlock`), reduzida ao que as telas
 * do e2e exercitam: o pedido pendente, o incidente, a execução filha, a espera que não migra e a etapa automática.
 */
function blockingReasonsOf(run: RunRecord): readonly string[] {
  const reasons: string[] = [];
  if (run.parentRunId !== undefined) {
    reasons.push('run_is_child');
  }
  if (run.pending !== null) {
    reasons.push('request_pending');
  }
  if (run.activations.some(waitingAs('incident'))) {
    reasons.push('incident_open');
  }
  if (run.activations.some(waitingAs('child'))) {
    reasons.push('child_run_in_progress');
  }
  if (run.activations.length !== 1) {
    reasons.push('not_single_waiting_step');
    return reasons;
  }
  const [only] = run.activations as readonly ActivationRecord[];
  if (only?.waiting === 'milestone') {
    reasons.push('milestone_or_capacity_wait');
  } else if (only?.waiting === 'activity') {
    reasons.push('automatic_step');
  }
  return reasons;
}

function waitingAs(
  waiting: ActivationRecord['waiting'],
): (activation: ActivationRecord) => boolean {
  return (activation) => activation.waiting === waiting;
}

/**
 * Marca um pedido de pausa pendente na execução, sem a aplicar: a execução passa a ter um motivo para não migrar. É o
 * caminho do teste que quer uma execução não migrável sem montar uma espera por vaga.
 */
export function markPauseRequested({
  world,
  runId,
}: {
  readonly world: ExecutionWorld;
  readonly runId: string;
}): void {
  const run = world.run(runId);
  world.saveRun({
    ...run,
    pending: {
      kind: 'pause',
      requestedBy: world.actor,
      reason: null,
      requestedAt: new Date().toISOString(),
    },
  });
}

function runsOfPlan(
  world: ExecutionWorld,
  plan: PlanState,
): readonly RunRecord[] {
  return world
    .listRuns({})
    .filter(
      (run) =>
        run.processId === plan.processId &&
        run.processVersion === plan.fromVersion &&
        run.lifecycle !== 'closed',
    );
}

function createPlan({ world, body }: MigrationRequest): ServiceAnswer {
  const asked = (body ?? {}) as JsonObject;
  const processId = asked.processId;
  const fromVersion = asked.fromVersion;
  const toVersion = asked.toVersion;
  if (
    typeof processId !== 'string' ||
    typeof fromVersion !== 'number' ||
    typeof toVersion !== 'number'
  ) {
    throw invalidInput(
      'O plano pede o processo e as versões de origem e de destino.',
    );
  }
  const state = stateOf(world);
  const plan: PlanState = {
    id: nextId(state, 'plan'),
    processId,
    fromVersion,
    toVersion,
    nodeMap: (asked.nodeMap ?? {}) as Readonly<Record<string, string>>,
    revision: 1,
  };
  state.plans.set(plan.id, plan);
  return { status: CREATED, body: planView(plan), revision: plan.revision };
}

function viewPlan({ world, params }: MigrationRequest): ServiceAnswer {
  const plan = planOf(stateOf(world), params.planId as string);
  return { status: OK, body: planView(plan), revision: plan.revision };
}

function replaceNodeMap({
  world,
  params,
  body,
}: MigrationRequest): ServiceAnswer {
  const plan = planOf(stateOf(world), params.planId as string);
  const asked = (body ?? {}) as JsonObject;
  if (typeof asked.nodeMap !== 'object' || asked.nodeMap === null) {
    throw invalidInput('O mapa de nós é obrigatório.');
  }
  plan.nodeMap = asked.nodeMap as Readonly<Record<string, string>>;
  plan.revision += 1;
  return { status: OK, body: planView(plan), revision: plan.revision };
}

function analysisView(analysis: AnalysisState): JsonObject {
  return {
    id: analysis.id,
    planId: analysis.planId,
    status: 'DONE',
    entries: analysis.entries.map((entry) => ({
      runId: entry.runId,
      verdict: entry.verdict,
      reasons: [...entry.reasons],
      cardId: entry.cardId,
      stepRef: entry.stepRef,
    })),
  };
}

/** A análise classifica as execuções em curso da versão de origem, na hora: o `run` simulado não tem fila para ela. */
function requestAnalysis({ world, params }: MigrationRequest): ServiceAnswer {
  const state = stateOf(world);
  const plan = planOf(state, params.planId as string);
  const entries = runsOfPlan(world, plan).map((run) => {
    const reasons = blockingReasonsOf(run);
    const [activation] = run.activations;
    return {
      runId: run.runId,
      cardId: run.cardId,
      stepRef: activation?.stepName ?? '',
      verdict: reasons.length === 0 ? MIGRATABLE : NOT_MIGRATABLE,
      reasons,
    };
  });
  const analysis: AnalysisState = {
    id: nextId(state, 'analysis'),
    planId: plan.id,
    entries,
  };
  state.analyses.set(analysis.id, analysis);
  return { status: ACCEPTED, body: analysisView(analysis) };
}

function viewAnalysis({ world, params }: MigrationRequest): ServiceAnswer {
  const state = stateOf(world);
  planOf(state, params.planId as string);
  const analysis = state.analyses.get(params.analysisId as string);
  if (analysis === undefined) {
    throw new ServiceRefusal({
      status: NOT_FOUND,
      code: 'not_found',
      message: 'A análise não existe.',
    });
  }
  return { status: OK, body: analysisView(analysis) };
}

function itemView(item: ItemState): JsonObject {
  return {
    runId: item.runId,
    status: item.status,
    ...(item.reason === null ? {} : { reason: item.reason }),
    ...(item.newRunId === null ? {} : { newRunId: item.newRunId }),
  };
}

function countOf(batch: BatchState, status: ItemStatus): number {
  return batch.items.filter((item) => item.status === status).length;
}

function batchView(batch: BatchState): JsonObject {
  return {
    id: batch.id,
    planId: batch.planId,
    analysisId: batch.analysisId,
    cancelled: batch.cancelled,
    items: batch.items.map(itemView),
    report: {
      done: countOf(batch, 'DONE'),
      failed: countOf(batch, 'FAILED'),
      cancelled: countOf(batch, 'CANCELLED'),
      pending: countOf(batch, 'PENDING'),
      inProgress: countOf(batch, 'IN_PROGRESS'),
    },
  };
}

function startBatch({ world, params, body }: MigrationRequest): ServiceAnswer {
  const state = stateOf(world);
  const plan = planOf(state, params.planId as string);
  const asked = (body ?? {}) as JsonObject;
  const analysis = state.analyses.get(String(asked.analysisId));
  if (analysis === undefined || analysis.planId !== plan.id) {
    throw invalidInput('A análise do lote não existe neste plano.');
  }
  const runIds = Array.isArray(asked.runIds) ? (asked.runIds as string[]) : [];
  if (runIds.length === 0 || runIds.length > MIGRATION_BATCH_LIMIT) {
    throw invalidInput(
      `Um lote leva de 1 a ${MIGRATION_BATCH_LIMIT} execuções.`,
    );
  }
  const migratable = new Set(
    analysis.entries
      .filter((entry) => entry.verdict === MIGRATABLE)
      .map((entry) => entry.runId),
  );
  const refused = runIds.find((runId) => !migratable.has(runId));
  if (refused !== undefined) {
    throw invalidInput(`A execução ${refused} não é migrável nesta análise.`);
  }
  const batch: BatchState = {
    id: nextId(state, 'batch'),
    planId: plan.id,
    analysisId: analysis.id,
    cancelled: false,
    items: runIds.map((runId) => ({
      runId,
      status: 'PENDING',
      reason: null,
      newRunId: null,
    })),
  };
  state.batches.set(batch.id, batch);
  return { status: ACCEPTED, body: batchView(batch) };
}

/**
 * Migra uma execução para a versão de destino do plano: a antiga fecha com `migrated` e aponta para a nova, que recebe as
 * etapas, os dados e as tarefas abertas, cada uma com id próprio. A checagem é a mesma da análise, feita de novo, porque
 * o estado pode ter mudado desde ela.
 */
function migrateRun({
  world,
  plan,
  runId,
}: {
  readonly world: ExecutionWorld;
  readonly plan: PlanState;
  readonly runId: string;
}): {
  readonly status: ItemStatus;
  readonly reason: string | null;
  readonly newRunId: string | null;
} {
  const old = world.run(runId);
  const [firstReason] = blockingReasonsOf(old);
  if (firstReason !== undefined) {
    return { status: 'FAILED', reason: firstReason, newRunId: null };
  }
  const newRunId = `${old.runId}-v${plan.toVersion}`;
  const taskIds = new Map<string, string>();
  for (const task of world.listTasks({ state: 'open' })) {
    if (task.runId !== old.runId) {
      continue;
    }
    const moved = world.addTask({
      ...task,
      taskId: `${task.taskId}-v${plan.toVersion}`,
      runId: newRunId,
      processVersion: plan.toVersion,
    });
    world.saveTask({ ...task, state: 'closed' });
    taskIds.set(task.taskId, moved.taskId);
  }
  const activations = old.activations.map((activation) => ({
    ...activation,
    taskId:
      activation.taskId === null
        ? null
        : (taskIds.get(activation.taskId) ?? activation.taskId),
  }));
  const created = world.addRun({
    ...old,
    runId: newRunId,
    migratedFrom: old.runId,
    processVersion: plan.toVersion,
    lifecycle: 'active',
    activations,
    pending: null,
    closing: null,
  });
  const closed = world.saveRun({
    ...old,
    lifecycle: 'closed',
    activations: [],
    pending: null,
    progress: undefined,
    collections: undefined,
    closing: {
      cause: 'migrated',
      outcome: null,
      reason: null,
      closedAt: new Date().toISOString(),
      migratedTo: newRunId,
    },
  });
  swapCardRun({
    world: world.board,
    cardId: old.cardId,
    fromRunId: old.runId,
    toRunId: newRunId,
  });
  world.record({
    run: closed,
    type: 'run.migrated.v1',
    body: {
      fromVersion: old.processVersion,
      toVersion: plan.toVersion,
      migratedTo: newRunId,
    },
  });
  world.record({
    run: created,
    type: 'run.started.v1',
    body: { migratedFrom: old.runId, processVersion: plan.toVersion },
  });
  return { status: 'DONE', reason: null, newRunId };
}

/**
 * Cada leitura do lote adianta um passo, como o motor adiantaria em segundo plano: o item em curso termina, e o próximo
 * da fila começa. Assim a tela mostra "Em fila", "Em curso" e "Migrada" pelo que o serviço devolve.
 */
function advance(
  world: ExecutionWorld,
  state: MigrationState,
  batch: BatchState,
): void {
  if (batch.cancelled) {
    return;
  }
  const plan = planOf(state, batch.planId);
  const running = batch.items.find((item) => item.status === 'IN_PROGRESS');
  if (running !== undefined) {
    const outcome = migrateRun({ world, plan, runId: running.runId });
    running.status = outcome.status;
    running.reason = outcome.reason;
    running.newRunId = outcome.newRunId;
    return;
  }
  const next = batch.items.find((item) => item.status === 'PENDING');
  if (next !== undefined) {
    next.status = 'IN_PROGRESS';
  }
}

function batchOf(state: MigrationState, batchId: string): BatchState {
  const batch = state.batches.get(batchId);
  if (batch === undefined) {
    throw new ServiceRefusal({
      status: NOT_FOUND,
      code: 'not_found',
      message: 'O lote de migração não existe.',
    });
  }
  return batch;
}

function viewBatch({ world, params }: MigrationRequest): ServiceAnswer {
  const state = stateOf(world);
  const batch = batchOf(state, params.batchId as string);
  advance(world, state, batch);
  return { status: OK, body: batchView(batch) };
}

function cancelBatch({ world, params }: MigrationRequest): ServiceAnswer {
  const state = stateOf(world);
  const batch = batchOf(state, params.batchId as string);
  batch.cancelled = true;
  for (const item of batch.items) {
    if (item.status === 'PENDING') {
      item.status = 'CANCELLED';
    }
  }
  return { status: OK, body: batchView(batch) };
}

/** Os handlers do `run` para a migração, pelo método e pelo caminho do contrato depois de `/v1/workspaces/{workspaceId}`. */
export const MIGRATION_HANDLERS: ServiceHandlers<ExecutionWorld> = {
  'post /migration-plans': createPlan,
  'get /migration-plans/{planId}': viewPlan,
  'patch /migration-plans/{planId}': replaceNodeMap,
  'post /migration-plans/{planId}/analyses': requestAnalysis,
  'get /migration-plans/{planId}/analyses/{analysisId}': viewAnalysis,
  'post /migration-plans/{planId}/batches': startBatch,
  'get /migration-batches/{batchId}': viewBatch,
  'post /migration-batches/{batchId}/cancellations': cancelBatch,
};
