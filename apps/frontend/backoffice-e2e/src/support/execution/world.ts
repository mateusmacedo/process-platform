import type { RunReservation } from '../board-service/execution-port';
import type { BoardWorld } from '../board-service/world';
import type { ProcessWorld } from '../process-service/world';
import { notFound } from '../service-refusal';
import type {
  JsonObject,
  RunLifecycle,
  RunRecord,
  TaskRecord,
  TimelineRecord,
} from './records';
import type { RunScript } from './run-scripts';
import type { TaskCaller } from './task-rules';

export interface ExecutionWorldParams {
  readonly workspaceId: string;
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
  /** Quem pede ao `task` agora: a pessoa da sessão de teste, com as permissões e os papéis dela no workspace. */
  readonly caller: () => TaskCaller;
}

export interface FactParams {
  readonly run: RunRecord;
  readonly type: string;
  readonly body?: JsonObject;
  /** Sem ele, a pessoa logada no e2e. */
  readonly actor?: string;
}

export interface RunQuery {
  /** Só as execuções nesta situação; sem ela, todas. */
  readonly lifecycle?: RunLifecycle;
}

export interface TaskQuery {
  readonly state?: string;
  readonly boardId?: string;
}

/**
 * O estado do `run` e do `task` simulados num teste: as execuções, a linha do tempo de cada uma e as tarefas, no
 * formato que os serviços guardam, mais o roteiro de cada processo (o caminho que a execução percorre). Cada teste
 * começa com o seu. O `board` e o `process` simulados são os do mesmo teste.
 */
export class ExecutionWorld {
  readonly workspaceId: string;
  readonly board: BoardWorld;
  readonly processes: ProcessWorld;
  private readonly callerNow: () => TaskCaller;
  private readonly scripts = new Map<string, RunScript>();
  private runList: readonly RunRecord[] = [];
  private taskList: readonly TaskRecord[] = [];
  private readonly timelines = new Map<string, readonly TimelineRecord[]>();
  private heldStarts: readonly RunReservation[] = [];
  private holding = false;
  private sequence = 0;

  constructor({ workspaceId, board, processes, caller }: ExecutionWorldParams) {
    this.workspaceId = workspaceId;
    this.board = board;
    this.processes = processes;
    this.callerNow = caller;
  }

  /** Quem age no e2e: a pessoa logada, a mesma do `board`. */
  get actor(): string {
    return this.board.actor;
  }

  /** Quem pede ao `task` neste instante, lido da sessão de teste e do `access` simulado a cada pedido. */
  get caller(): TaskCaller {
    return this.callerNow();
  }

  get runs(): readonly RunRecord[] {
    return this.runList;
  }

  get tasks(): readonly TaskRecord[] {
    return this.taskList;
  }

  /** Um número novo, para os ids das ativações e dos fatos. */
  nextNumber(): number {
    this.sequence += 1;
    return this.sequence;
  }

  /** Define o caminho das execuções do processo; vale para as que começarem depois. */
  script(script: RunScript): void {
    this.scripts.set(script.processId, script);
  }

  scriptOf(processId: string): RunScript {
    const script = this.scripts.get(processId);
    if (script === undefined) {
      throw new Error(`O e2e não tem roteiro para o processo ${processId}.`);
    }
    return script;
  }

  /** Segura os próximos inícios: o card fica reservado, e o `run` ainda não conhece a execução (`404`). */
  holdStarts(): void {
    this.holding = true;
  }

  get holdsStarts(): boolean {
    return this.holding;
  }

  holdStart(reservation: RunReservation): void {
    this.heldStarts = [...this.heldStarts, reservation];
  }

  /** Para de segurar os inícios e devolve os que esperavam, na ordem em que foram pedidos. */
  takeHeldStarts(): readonly RunReservation[] {
    const held = this.heldStarts;
    this.holding = false;
    this.heldStarts = [];
    return held;
  }

  addRun(run: RunRecord): RunRecord {
    this.runList = [...this.runList, run];
    return run;
  }

  /** Grava a versão nova da execução no lugar da que tem o mesmo `runId`. */
  saveRun(run: RunRecord): RunRecord {
    this.runList = this.runList.map((candidate) =>
      candidate.runId === run.runId ? run : candidate,
    );
    return run;
  }

  addTask(task: TaskRecord): TaskRecord {
    this.taskList = [...this.taskList, task];
    return task;
  }

  saveTask(task: TaskRecord): TaskRecord {
    this.taskList = this.taskList.map((candidate) =>
      candidate.taskId === task.taskId ? task : candidate,
    );
    return task;
  }

  /** A execução do workspace, ou a recusa `404 not_found` como o `run` a faz. */
  run(runId: string): RunRecord {
    const found = this.runList.find((run) => run.runId === runId);
    if (found === undefined) {
      throw notFound('Execução não encontrada.');
    }
    return found;
  }

  /** As execuções do workspace, das mais antigas para as mais novas. */
  listRuns({ lifecycle }: RunQuery): readonly RunRecord[] {
    if (lifecycle === undefined) {
      return this.runList;
    }
    return this.runList.filter((run) => run.lifecycle === lifecycle);
  }

  runsOfCard(cardId: string): readonly RunRecord[] {
    return this.runList.filter((run) => run.cardId === cardId);
  }

  /** A tarefa do workspace; `undefined` sem ela. */
  findTask(taskId: string): TaskRecord | undefined {
    return this.taskList.find((task) => task.taskId === taskId);
  }

  task(taskId: string): TaskRecord {
    const found = this.findTask(taskId);
    if (found === undefined) {
      throw notFound('Tarefa não encontrada.');
    }
    return found;
  }

  listTasks({ state, boardId }: TaskQuery): readonly TaskRecord[] {
    return this.taskList.filter(
      (task) =>
        (state === undefined || task.state === state) &&
        (boardId === undefined || task.boardId === boardId),
    );
  }

  /** Acrescenta um fato à linha do tempo da execução. */
  record({ run, type, body = {}, actor = this.actor }: FactParams): void {
    const number = this.nextNumber();
    const fact: TimelineRecord = {
      eventId: `event-${number}`,
      type,
      occurredAt: new Date().toISOString(),
      actor,
      correlationId: run.runId,
      causationId: run.runId,
      body,
    };
    const current = this.timelines.get(run.runId) ?? [];
    this.timelines.set(run.runId, [...current, fact]);
  }

  /** A linha do tempo da execução, do fato mais recente ao mais antigo, como o `run` a devolve. */
  timeline(runId: string): readonly TimelineRecord[] {
    return [...(this.timelines.get(runId) ?? [])].reverse();
  }

  /** Os nomes das etapas que esperam uma pessoa no card, para o teste esperar o efeito de uma ação. */
  openStepNames(cardId: string): readonly string[] {
    return this.taskList
      .filter((task) => task.cardId === cardId && task.state === 'open')
      .map((task) => task.stepName);
  }

  /** A situação da última execução do card; `undefined` sem nenhuma. */
  lifecycleOf(cardId: string): RunLifecycle | undefined {
    return this.runsOfCard(cardId).at(-1)?.lifecycle;
  }
}
