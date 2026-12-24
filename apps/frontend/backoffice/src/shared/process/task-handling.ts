import type {
  TaskClaim,
  TaskData,
  TaskState,
} from '@/shared/api/task-contract';

import { entryName, type WorkspaceDirectory } from './workspace-directory';

/** Quem olha a tarefa, com o que a tela precisa para mostrar só as ações que o `task` aceita. */
export interface TaskViewer {
  /** O id da pessoa na sessão; sem ele, a tela não sabe se a posse da tarefa é da pessoa. */
  readonly personId?: string;
  /** `tasks:complete`: assumir, devolver e decidir. */
  readonly completes: boolean;
  /** `tasks:assign`: reatribuir, alterar a prioridade e ver as tarefas pelas quais outros respondem. */
  readonly assigns: boolean;
}

/** As ações que a tela oferece; a que o `task` recusaria não aparece. */
export interface TaskActions {
  readonly claim: boolean;
  readonly release: boolean;
  readonly decide: boolean;
  /**
   * A decisão espera a retomada: a tarefa está bloqueada pela pausa da execução, e a pessoa a decidiria depois dela. A
   * tela mostra "Decidir" desabilitado, porque o `task` recusa a bloqueada com `run_paused`.
   */
  readonly decideAfterResume: boolean;
  readonly reassign: boolean;
  readonly prioritize: boolean;
}

const FINAL_STATES: ReadonlySet<TaskState> = new Set([
  'superseded',
  'closed',
  'expired',
]);

/** A tarefa ainda espera alguém: aberta, ou bloqueada pela pausa da execução. */
export function isPending(state: TaskState): boolean {
  return state === 'open' || state === 'blocked';
}

export interface OverdueParams {
  readonly task: Pick<TaskData, 'dueAt' | 'state'>;
  readonly now: Date;
}

/** O prazo passou: a tarefa venceu, ou ainda espera, mas o `task` já recusa assumir e decidir. */
export function isOverdue({ task, now }: OverdueParams): boolean {
  if (task.state === 'expired') {
    return true;
  }
  if (task.dueAt === null) {
    return false;
  }
  const due = new Date(task.dueAt);
  return !Number.isNaN(due.getTime()) && due <= now;
}

export interface ClaimOwnerParams {
  readonly claim: TaskClaim | null;
  readonly viewer: TaskViewer;
}

/** A tarefa está com a pessoa que olha. */
export function isClaimedByViewer({
  claim,
  viewer,
}: ClaimOwnerParams): boolean {
  return (
    claim !== null &&
    viewer.personId !== undefined &&
    claim.personId === viewer.personId
  );
}

export interface TaskActionsParams {
  readonly task: TaskData;
  readonly viewer: TaskViewer;
  readonly now: Date;
}

/**
 * O que a pessoa pode fazer com a tarefa: assumir e decidir pedem `tasks:complete`, a tarefa pendente, no prazo e de
 * quem responde por ela (decidir, também livre ou com a pessoa, e fora da pausa); devolver, a tarefa com a pessoa;
 * reatribuir e alterar a prioridade, `tasks:assign` e a tarefa que não terminou. Quem responde pela tarefa é o `task`
 * que diz (`eligible`).
 */
export function taskActionsOf(params: TaskActionsParams): TaskActions {
  const { task, viewer, now } = params;
  const pending = isPending(task.state);
  const mine = isClaimedByViewer({ claim: task.claim, viewer });
  const canWork =
    viewer.completes && pending && task.eligible && !isOverdue({ task, now });
  const decidable = canWork && (task.claim === null || mine);
  const distributable = viewer.assigns && !FINAL_STATES.has(task.state);
  return {
    claim: canWork && task.claim === null,
    release: viewer.completes && pending && mine,
    decide: decidable && task.state === 'open',
    decideAfterResume: decidable && task.state === 'blocked',
    reassign: distributable,
    prioritize: distributable,
  };
}

export interface OwnerTextParams {
  /** O id de quem assumiu a tarefa; `null` enquanto ela está livre. */
  readonly owner: string | null;
  readonly directory: WorkspaceDirectory | null;
  readonly viewer: TaskViewer;
}

/** O dono efetivo da tarefa: "Ninguém", "Você" ou o nome de quem assumiu. */
export function ownerText(params: OwnerTextParams): string {
  const { owner, directory, viewer } = params;
  if (owner === null) {
    return 'Ninguém';
  }
  if (owner === viewer.personId) {
    return 'Você';
  }
  const name = directory
    ? entryName({ entries: directory.people, id: owner })
    : undefined;
  return name ?? 'Outra pessoa';
}

export interface ClaimTextParams {
  readonly claim: TaskClaim | null;
  readonly directory: WorkspaceDirectory | null;
  readonly viewer: TaskViewer;
}

/** Quem está com a tarefa: "Ninguém", "Você" ou o nome de quem assumiu. */
export function claimText(params: ClaimTextParams): string {
  const { claim, directory, viewer } = params;
  return ownerText({ owner: claim?.personId ?? null, directory, viewer });
}

const MOMENT = new Intl.DateTimeFormat('pt-BR', {
  dateStyle: 'short',
  timeStyle: 'short',
});

/** Data e hora curtas em PT-BR; vazio quando o texto não é um instante. */
export function momentText(at: string): string {
  const date = new Date(at);
  return Number.isNaN(date.getTime()) ? '' : MOMENT.format(date);
}

/** O prazo na tela: "Sem prazo", a data e a hora, ou a data marcada como vencida. */
export function dueText(params: OverdueParams): string {
  const { task } = params;
  if (task.dueAt === null) {
    return 'Sem prazo';
  }
  const at = momentText(task.dueAt);
  return isOverdue(params) ? `Vencido em ${at}` : at;
}
