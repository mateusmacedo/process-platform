import type { ExecutionWorld } from '../execution/world';

/** O que o `run` calcularia ao abrir a tarefa e o desenho, sozinho, não diz. */
export interface TaskContext {
  /** O assunto calculado pela expressão do bloco; sem ele, vale o nome da etapa, como no cálculo que falha. */
  readonly subject?: string;
  /** Quantos campos ficaram de fora porque os dados passaram do limite. */
  readonly omittedFields?: number;
  /** A tarefa abriu antes de existirem o assunto e os dados: vem sem instruções e sem dados do processo. */
  readonly legacy?: boolean;
}

type ContextByTask = Map<string, TaskContext>;

/** NOTE: o registro da tarefa é do motor simulado e não leva isto; fica à parte, como a história da prioridade. */
const CONTEXTS = new WeakMap<ExecutionWorld, ContextByTask>();

const NO_CONTEXT: TaskContext = {};

export interface TaskContextKey {
  readonly world: ExecutionWorld;
  readonly taskId: string;
}

export interface GiveContextParams extends TaskContextKey {
  readonly context: TaskContext;
}

/** Diz com que assunto e com que corte a tarefa abriu; vale na leitura seguinte. */
export function giveTaskContext({
  world,
  taskId,
  context,
}: GiveContextParams): void {
  const contexts = CONTEXTS.get(world) ?? new Map<string, TaskContext>();
  contexts.set(taskId, context);
  CONTEXTS.set(world, contexts);
}

export function taskContextOf({ world, taskId }: TaskContextKey): TaskContext {
  return CONTEXTS.get(world)?.get(taskId) ?? NO_CONTEXT;
}
