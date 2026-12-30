export type RealtimeResourceType =
  | 'board'
  | 'column'
  | 'card'
  | 'run'
  | 'task'
  | 'suggestion';

export interface RealtimeResourceRevision {
  readonly type: RealtimeResourceType;
  readonly id: string;
  readonly revision: number;
}

export interface RealtimeScope {
  readonly boardId?: string;
  readonly cardId?: string;
  readonly runId?: string;
  readonly taskId?: string;
}

/** O aviso `change` do servidor: o recurso que mudou, com a revisão, e onde ele fica. */
export interface RealtimeChange {
  readonly resource: RealtimeResourceRevision;
  readonly scope: RealtimeScope;
}

export type RealtimeStatus = 'connecting' | 'open' | 'reconnecting';

export interface RealtimeReady {
  /** `true` quando a conexão voltou depois de uma queda ou reabriu depois de fechar de vez: algo pode ter mudado sem aviso. */
  readonly afterDrop: boolean;
}

export interface RealtimeListener {
  readonly change: (change: RealtimeChange) => void;
  /** O servidor perdeu a continuidade dos avisos: a tela relê tudo. */
  readonly reset: () => void;
  readonly ready: (ready: RealtimeReady) => void;
  readonly status: (status: RealtimeStatus) => void;
  /**
   * O servidor recusou a conexão de vez (sessão ausente, erro ou indisponível, sem dizer qual): o canal segue
   * reconectando e reabre sozinho, e a tela pode conferir a sessão.
   */
  readonly closed: () => void;
}

export interface RealtimeOpenParams {
  readonly workspaceId: string;
  /** Os recursos que a tela mostra, no formato `<tipo>:<id>` (`board:b1`, `run:r1`) ou `tasks:mine`. */
  readonly resources: readonly string[];
  readonly listener: RealtimeListener;
}

export interface RealtimeSubscription {
  readonly close: () => void;
}

/** A porta de tempo real: uma conexão por tela com todos os recursos que ela mostra. */
export interface RealtimeChannel {
  readonly open: (params: RealtimeOpenParams) => RealtimeSubscription;
}

export function resourceKey(resource: {
  readonly type: string;
  readonly id: string;
}): string {
  return `${resource.type}:${resource.id}`;
}
