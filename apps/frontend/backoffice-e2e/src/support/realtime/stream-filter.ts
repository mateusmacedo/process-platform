/** Os tipos de recurso que o registro de mudanças dos donos avisa, como o `RealtimeChangeData` do BFF. */
export type RealtimeResourceType = 'board' | 'column' | 'card' | 'run' | 'task';

/** Onde o recurso vive: o quadro, o card, a execução e a tarefa, quando cabem. */
export interface RealtimeScope {
  readonly boardId?: string;
  readonly cardId?: string;
  readonly runId?: string;
  readonly taskId?: string;
}

export interface RealtimeResourceRevision {
  readonly type: RealtimeResourceType;
  readonly id: string;
  readonly revision: number;
}

/** O `data` do evento `change`: o recurso que mudou, com a revisão depois da mudança, e o escopo dele. */
export interface RealtimeChangeData {
  readonly resource: RealtimeResourceRevision;
  readonly scope: RealtimeScope;
}

type ChangeOwner = 'board' | 'run' | 'task';
type WatchedKind = 'board' | 'card' | 'run' | 'tasks';

/** Um recurso que a tela pediu no `resource` da conexão (`board:<id>`, `card:<id>`, `run:<id>` ou `tasks:mine`). */
export interface WatchedResource {
  readonly kind: WatchedKind;
  readonly id: string;
}

const WATCHED_KINDS: readonly string[] = ['board', 'card', 'run', 'tasks'];

const OWNERS_OF: Readonly<Record<WatchedKind, readonly ChangeOwner[]>> = {
  board: ['board'],
  card: ['board', 'run', 'task'],
  run: ['run', 'task'],
  tasks: ['task'],
};

const OWNER_OF_TYPE: Readonly<Record<RealtimeResourceType, ChangeOwner>> = {
  board: 'board',
  column: 'board',
  card: 'board',
  run: 'run',
  task: 'task',
};

function isWatchedKind(kind: string): kind is WatchedKind {
  return WATCHED_KINDS.includes(kind);
}

/** Lê os `resource` da conexão; o que não tem a forma do contrato fica de fora (o contrato já acusou o desvio). */
export function watchedOf(resources: readonly string[]): WatchedResource[] {
  const watched: WatchedResource[] = [];
  for (const resource of resources) {
    const separator = resource.indexOf(':');
    const kind = resource.slice(0, separator);
    if (separator > 0 && isWatchedKind(kind)) {
      watched.push({ kind, id: resource.slice(separator + 1) });
    }
  }
  return watched;
}

interface WatchedChange {
  readonly watched: WatchedResource;
  readonly change: RealtimeChangeData;
}

function scopeMatches({ watched, change }: WatchedChange): boolean {
  const { scope } = change;
  switch (watched.kind) {
    case 'board':
      return scope.boardId === watched.id;
    case 'card':
      return scope.cardId === watched.id;
    case 'run':
      return scope.runId === watched.id;
    case 'tasks':
      return true;
  }
}

export interface WantedParams {
  readonly watched: readonly WatchedResource[];
  readonly change: RealtimeChangeData;
}

/**
 * Se a conexão recebe o aviso, pelo recorte do BFF (`WatchedResource.matches`): o dono do recurso que mudou precisa ser
 * um dos que o recurso pedido acompanha, e o escopo precisa ser o dele; `tasks:mine` recebe todo o registro do `task`.
 */
export function wants({ watched, change }: WantedParams): boolean {
  const owner = OWNER_OF_TYPE[change.resource.type];
  for (const resource of watched) {
    const followsOwner = OWNERS_OF[resource.kind].includes(owner);
    if (followsOwner && scopeMatches({ watched: resource, change })) {
      return true;
    }
  }
  return false;
}
