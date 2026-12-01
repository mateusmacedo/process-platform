import { readRunningCards } from './board-run';
import { runName, stoppedSteps } from './board-runs';
import type { CollectRunsParams } from './board-runs-source';

/** Etapa de um processo que espera a ação de uma pessoa, como a caixa de tarefas a mostra. */
export interface BoardTask {
  /** Quadro, card e ficha da etapa: única na lista. */
  readonly id: string;
  readonly boardName: string;
  /** O código e o título do card. */
  readonly cardLabel: string;
  /** Endereço do card no quadro, onde a tarefa é resolvida. */
  readonly cardHref: string;
  readonly processName: string;
  /** Versão do processo em que a execução começou. */
  readonly version: number;
  /** Nome da etapa, precedido dos subprocessos que a contêm. */
  readonly step: string;
  /** Papel de quem resolve a etapa; `undefined` quando o processo não diz. */
  readonly role?: string;
  /** Responsável pelo card; `undefined` quando o card não tem. */
  readonly assignee?: string;
  /** Desde quando a etapa espera (ISO 8601). */
  readonly since: string;
  /** Prazo da etapa (ISO 8601), quando ela tem. */
  readonly dueAt?: string;
  /** O prazo da etapa, ou o de um subprocesso que a contém, já passou. */
  readonly overdue: boolean;
  /** A execução está pausada: a etapa só aceita ação depois da retomada. */
  readonly paused: boolean;
  /** A etapa foi entregue a um card filho, que a executa. */
  readonly delegated: boolean;
}

export interface BoardTasksParams {
  readonly boardId: string;
  readonly boardName: string;
  /** O conteúdo do quadro (`board`), como veio da API ou do navegador, ainda sem formato garantido. */
  readonly board: unknown;
  /** Instante da consulta (ISO 8601), para dizer o que está atrasado. */
  readonly at: string;
}

function filled(text: string | undefined): string | undefined {
  const trimmed = (text ?? '').trim();
  return trimmed === '' ? undefined : trimmed;
}

/**
 * Tarefas dos cards das colunas de um quadro, na ordem da tela: toda etapa em que uma execução em andamento espera uma
 * ação. A etapa parada numa junção não entra, porque espera os outros caminhos, e não uma pessoa.
 */
export function boardTasksOf(params: BoardTasksParams): readonly BoardTask[] {
  const { boardId, boardName, board, at } = params;
  const tasks: BoardTask[] = [];
  for (const card of readRunningCards({ boardId, board })) {
    for (const stopped of stoppedSteps({ card, at })) {
      const { active } = stopped;
      if (active.state !== 'pending') {
        continue;
      }
      tasks.push({
        id: `${boardId}:${card.cardId}:${active.token.id}`,
        boardName,
        cardLabel: card.cardLabel,
        cardHref: card.cardHref,
        processName: runName(card),
        version: card.run.version,
        step: stopped.label,
        role: filled(active.step.role),
        assignee: card.assignee,
        since: active.token.since,
        dueAt: active.dueAt,
        overdue: stopped.overdue,
        paused: card.run.pausedAt !== undefined,
        delegated: active.token.delegateId !== undefined,
      });
    }
  }
  return tasks;
}

/** As atrasadas primeiro; depois, as que esperam há mais tempo. O empate fica na ordem em que as tarefas vieram. */
export function sortTasks(tasks: readonly BoardTask[]): readonly BoardTask[] {
  return [...tasks].sort((a, b) => {
    if (a.overdue !== b.overdue) {
      return a.overdue ? -1 : 1;
    }
    return Date.parse(a.since) - Date.parse(b.since);
  });
}

/** As tarefas que a leitura achou. */
export interface LoadedBoardTasks {
  readonly kind: 'loaded';
  /** As atrasadas primeiro; depois, as que esperam há mais tempo. */
  readonly tasks: readonly BoardTask[];
  /** Nomes dos quadros que não deu para ler: com algum, a lista pode estar incompleta. */
  readonly unreadBoards: readonly string[];
}

/** Junta as tarefas dos quadros lidos e os nomes dos que não deu para ler. */
export function collectTasks(params: CollectRunsParams): LoadedBoardTasks {
  const { entries, at } = params;
  const tasks: BoardTask[] = [];
  const unreadBoards: string[] = [];
  for (const entry of entries) {
    const { content } = entry;
    if (content.kind === 'unread') {
      unreadBoards.push(entry.name);
    }
    if (content.kind === 'read') {
      const found = boardTasksOf({
        boardId: entry.id,
        boardName: entry.name,
        board: content.board,
        at,
      });
      tasks.push(...found);
    }
  }
  return { kind: 'loaded', tasks: sortTasks(tasks), unreadBoards };
}

/**
 * Valor do filtro de responsável que escolhe as tarefas de card sem responsável. NOTE: é um texto que ninguém usa como
 * nome; se alguém se chamasse assim, o filtro dessa pessoa mostraria as tarefas sem responsável.
 */
export const UNASSIGNED = '@sem-responsavel';

/** O que a pessoa escolheu ver na caixa de tarefas. */
export interface TaskFilter {
  /** Papel escolhido; vazio, todos. */
  readonly role: string;
  /** Responsável escolhido; vazio, todos; `UNASSIGNED`, as de card sem responsável. */
  readonly assignee: string;
  readonly overdueOnly: boolean;
}

export const NO_TASK_FILTER: TaskFilter = {
  role: '',
  assignee: '',
  overdueOnly: false,
};

interface TaskCheck {
  readonly task: BoardTask;
  readonly filter: TaskFilter;
}

function matchesAssignee({ task, filter }: TaskCheck): boolean {
  if (filter.assignee === '') {
    return true;
  }
  if (filter.assignee === UNASSIGNED) {
    return task.assignee === undefined;
  }
  return task.assignee === filter.assignee;
}

function passes(check: TaskCheck): boolean {
  const { task, filter } = check;
  if (filter.role !== '' && task.role !== filter.role) {
    return false;
  }
  if (filter.overdueOnly && !task.overdue) {
    return false;
  }
  return matchesAssignee(check);
}

export interface FilterTasksParams {
  readonly tasks: readonly BoardTask[];
  readonly filter: TaskFilter;
}

/** As tarefas que passam no filtro, na mesma ordem. */
export function filterTasks(params: FilterTasksParams): readonly BoardTask[] {
  const { tasks, filter } = params;
  return tasks.filter((task) => passes({ task, filter }));
}

export interface KnownTaskFilterParams {
  readonly filter: TaskFilter;
  /** Papéis que aparecem nas tarefas de agora. */
  readonly roles: readonly string[];
  /** Responsáveis que aparecem nas tarefas de agora. */
  readonly assignees: readonly string[];
}

/**
 * O filtro só com o que ainda existe nas tarefas: o papel ou o responsável lembrado que não aparece mais vale como
 * "todos", para a lista não ficar vazia por uma escolha que a tela nem mostra.
 */
export function knownTaskFilter(params: KnownTaskFilterParams): TaskFilter {
  const { filter, roles, assignees } = params;
  const knownAssignee =
    filter.assignee === UNASSIGNED || assignees.includes(filter.assignee);
  return {
    role: roles.includes(filter.role) ? filter.role : '',
    assignee: knownAssignee ? filter.assignee : '',
    overdueOnly: filter.overdueOnly,
  };
}

function sortedNames(names: ReadonlySet<string>): readonly string[] {
  return [...names].sort((a, b) => a.localeCompare(b, 'pt-BR'));
}

/** Papéis que aparecem nas tarefas, em ordem alfabética. */
export function taskRoles(tasks: readonly BoardTask[]): readonly string[] {
  const names = new Set<string>();
  for (const task of tasks) {
    if (task.role !== undefined) {
      names.add(task.role);
    }
  }
  return sortedNames(names);
}

/** Responsáveis que aparecem nas tarefas, em ordem alfabética. */
export function taskAssignees(tasks: readonly BoardTask[]): readonly string[] {
  const names = new Set<string>();
  for (const task of tasks) {
    if (task.assignee !== undefined) {
      names.add(task.assignee);
    }
  }
  return sortedNames(names);
}
