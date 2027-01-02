import type { DescriptionMode } from './description-session';

/** O que a aba guarda para reencontrar o pedido depois de recarregar; nunca o texto da descrição. */
export interface GuardedRequest {
  readonly idempotencyKey: string;
  readonly processId: string;
  readonly draftRevision: number;
  readonly levelPath: readonly string[];
  /** O pedido levou um desenho não salvo, que o recarregar perde. */
  readonly unsaved: boolean;
  /** Ausente no pedido guardado antes de haver dois modos, que era sempre de descrição. */
  readonly mode?: DescriptionMode;
  readonly suggestionId?: string;
}

export interface GuardOwner {
  readonly workspaceId: string;
  readonly processId: string;
  /** Sem o id da pessoa, a aba não guarda nada: outra pessoa nela herdaria o pedido. */
  readonly personId: string | undefined;
}

function guardKey({ workspaceId, processId, personId }: GuardOwner) {
  if (personId === undefined) {
    return null;
  }
  return `backoffice-description-request:${JSON.stringify([workspaceId, processId, personId])}`;
}

export function readRequestGuard(owner: GuardOwner): GuardedRequest | null {
  const key = guardKey(owner);
  if (key === null) {
    return null;
  }
  try {
    const stored = window.sessionStorage.getItem(key);
    return stored === null ? null : (JSON.parse(stored) as GuardedRequest);
  } catch {
    // WHY: armazenamento bloqueado ou conteúdo estragado só tira a retomada; o pedido segue no serviço.
    return null;
  }
}

export interface GuardWriting {
  readonly owner: GuardOwner;
  readonly request: GuardedRequest;
}

export function writeRequestGuard({ owner, request }: GuardWriting): void {
  const key = guardKey(owner);
  if (key === null) {
    return;
  }
  try {
    window.sessionStorage.setItem(key, JSON.stringify(request));
  } catch {
    // WHY: sem armazenamento, o pedido continua; só não volta depois de recarregar.
  }
}

export function removeRequestGuard(owner: GuardOwner): void {
  const key = guardKey(owner);
  if (key === null) {
    return;
  }
  try {
    window.sessionStorage.removeItem(key);
  } catch {
    // WHY: a guarda que sobra é conferida no serviço antes de qualquer retomada.
  }
}
