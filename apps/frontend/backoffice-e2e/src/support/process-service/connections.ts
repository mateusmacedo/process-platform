import { ServiceRefusal } from '../service-refusal';
import { FIXED_TIME } from './records';
import { sameName } from './stored';

const NOT_FOUND = 404;
const FIRST_REVISION = 1;
const DEFAULT_CAPACITY = 5;
export const DEFAULT_RATE_PER_MINUTE = 60;

export type ConnectionType = 'http' | 'email';

/** O que quem administra o espaço configura numa conexão: tudo menos o id, as datas, a revisão e o segredo. */
export interface ConnectionSettings {
  readonly name: string;
  readonly type: ConnectionType;
  readonly destination: string;
  readonly capacity: number;
  readonly ratePerMinute: number;
  /** Só `email`; vazia aceita qualquer destinatário. */
  readonly allowedRecipientDomains: readonly string[];
  readonly idempotencyHeader: string | null;
  readonly authHeader: string | null;
}

/** Uma conexão como o `process` a devolve. O segredo fica à parte (`ConnectionStore.secretOf`) e nunca entra aqui. */
export interface StoredConnection extends ConnectionSettings {
  readonly connectionId: string;
  readonly workspaceId: string;
  readonly secretConfigured: boolean;
  readonly createdAt: string;
  readonly updatedAt: string;
  readonly revision: number;
}

/** A conexão que o teste põe no serviço antes do `goto`; o segredo exige `authHeader`, como no serviço. */
export interface ConnectionSeed {
  readonly connectionId: string;
  readonly name: string;
  readonly type: ConnectionType;
  readonly destination: string;
  readonly capacity?: number;
  readonly ratePerMinute?: number;
  readonly allowedRecipientDomains?: readonly string[];
  readonly idempotencyHeader?: string;
  readonly authHeader?: string;
  readonly secret?: string;
}

/** A criação: as configurações já conferidas e o segredo, quando veio. */
export interface ConnectionCreation {
  readonly settings: ConnectionSettings;
  readonly secret: string | undefined;
}

/** O que acontece com o segredo numa alteração: fica, troca pelo valor novo ou sai. */
export type SecretChange =
  | { readonly kind: 'keep' }
  | { readonly kind: 'replace'; readonly value: string }
  | { readonly kind: 'remove' };

/** A alteração de uma conexão: as configurações novas, já conferidas, e o destino do segredo. */
export interface ConnectionUpdate {
  readonly current: StoredConnection;
  readonly settings: ConnectionSettings;
  readonly secret: SecretChange;
}

export interface SecretOutcome {
  readonly current: StoredConnection;
  readonly secret: SecretChange;
}

/** Se a conexão fica com segredo depois da alteração: o tirado sai, o novo entra e o ausente mantém o atual. */
export function secretAfter({ current, secret }: SecretOutcome): boolean {
  if (secret.kind === 'remove') {
    return false;
  }
  return current.secretConfigured || secret.kind === 'replace';
}

interface SecretWrite {
  readonly connectionId: string;
  readonly secret: SecretChange;
}

function connectionNotFound(connectionId: string): ServiceRefusal {
  return new ServiceRefusal({
    status: NOT_FOUND,
    code: 'connection_not_found',
    message: `A conexão ${connectionId} não existe no workspace.`,
  });
}

interface SettingsPair {
  readonly before: ConnectionSettings;
  readonly after: ConnectionSettings;
}

function sameSettings({ before, after }: SettingsPair): boolean {
  return (
    before.name === after.name &&
    before.destination === after.destination &&
    before.capacity === after.capacity &&
    before.ratePerMinute === after.ratePerMinute &&
    before.allowedRecipientDomains.join(',') ===
      after.allowedRecipientDomains.join(',') &&
    before.idempotencyHeader === after.idempotencyHeader &&
    before.authHeader === after.authHeader
  );
}

/** A ordem do `sort`, que recebe os dois lados soltos. */
function compareByName(
  left: StoredConnection,
  right: StoredConnection,
): number {
  return left.name.toLowerCase().localeCompare(right.name.toLowerCase());
}

/**
 * As conexões do workspace no `process` simulado, novas em cada teste. Cada comando grava a versão nova do registro, e
 * o segredo mora num cofre à parte, como no Secrets Manager: a resposta só diz se ele existe.
 */
export class ConnectionStore {
  private readonly workspaceId: string;
  private readonly records: StoredConnection[] = [];
  private readonly secrets = new Map<string, string>();
  private readonly used = new Set<string>();
  private created = 0;

  constructor(workspaceId: string) {
    this.workspaceId = workspaceId;
  }

  /** Põe a conexão no serviço, no lugar da que tiver o mesmo id, na revisão 1. */
  seed(seed: ConnectionSeed): StoredConnection {
    const record: StoredConnection = {
      connectionId: seed.connectionId,
      workspaceId: this.workspaceId,
      name: seed.name,
      type: seed.type,
      destination: seed.destination,
      capacity: seed.capacity ?? DEFAULT_CAPACITY,
      ratePerMinute: seed.ratePerMinute ?? DEFAULT_RATE_PER_MINUTE,
      allowedRecipientDomains: seed.allowedRecipientDomains ?? [],
      idempotencyHeader: seed.idempotencyHeader ?? null,
      authHeader: seed.authHeader ?? null,
      secretConfigured: seed.secret !== undefined,
      createdAt: FIXED_TIME,
      updatedAt: FIXED_TIME,
      revision: FIRST_REVISION,
    };
    this.save(record);
    if (seed.secret !== undefined) {
      this.secrets.set(record.connectionId, seed.secret);
    }
    return record;
  }

  /** As conexões do workspace, por nome, como o serviço lista. */
  all(): readonly StoredConnection[] {
    return [...this.records].sort(compareByName);
  }

  find(connectionId: string): StoredConnection | undefined {
    return this.records.find((item) => item.connectionId === connectionId);
  }

  /** A conexão do workspace, ou a recusa `404 connection_not_found`, como o serviço a faz. */
  get(connectionId: string): StoredConnection {
    const record = this.find(connectionId);
    if (record === undefined) {
      throw connectionNotFound(connectionId);
    }
    return record;
  }

  /** A conexão que já usa o nome, sem diferença de maiúsculas nem de espaços nas pontas. */
  nameTakenBy(name: string): StoredConnection | undefined {
    return this.records.find((item) => sameName(item.name, name));
  }

  create({ settings, secret }: ConnectionCreation): StoredConnection {
    const record: StoredConnection = {
      ...settings,
      connectionId: this.nextId(),
      workspaceId: this.workspaceId,
      secretConfigured: secret !== undefined,
      createdAt: FIXED_TIME,
      updatedAt: FIXED_TIME,
      revision: FIRST_REVISION,
    };
    this.save(record);
    if (secret !== undefined) {
      this.secrets.set(record.connectionId, secret);
    }
    return record;
  }

  /** Grava a alteração na revisão seguinte; sem mudança nenhuma, a conexão fica como está, como no serviço. */
  update({ current, settings, secret }: ConnectionUpdate): StoredConnection {
    const secretConfigured = secretAfter({ current, secret });
    const unchanged =
      sameSettings({ before: current, after: settings }) &&
      secretConfigured === current.secretConfigured &&
      secret.kind !== 'replace';
    if (unchanged) {
      return current;
    }
    const record: StoredConnection = {
      ...current,
      ...settings,
      secretConfigured,
      revision: current.revision + 1,
    };
    this.save(record);
    this.applySecret({ connectionId: current.connectionId, secret });
    return record;
  }

  /** Tira a conexão e o segredo dela. */
  remove(connectionId: string): void {
    const index = this.records.findIndex(
      (item) => item.connectionId === connectionId,
    );
    if (index >= 0) {
      this.records.splice(index, 1);
    }
    this.secrets.delete(connectionId);
  }

  /** Uma versão publicada passa a usar a conexão: a remoção recebe `409 connection_in_use`. */
  markInUse(connectionId: string): void {
    this.used.add(connectionId);
  }

  isInUse(connectionId: string): boolean {
    return this.used.has(connectionId);
  }

  /** O segredo guardado no cofre, que nenhuma resposta traz; use com `expect.poll` para esperar a gravação. */
  secretOf(connectionId: string): string | undefined {
    return this.secrets.get(connectionId);
  }

  /** A conexão pelo nome, ou `undefined`; use com `expect.poll` para esperar o comando do painel. */
  byName(name: string): StoredConnection | undefined {
    return this.nameTakenBy(name);
  }

  /** O próximo `connection-<n>` livre, sem colidir com o id de uma conexão semeada. */
  private nextId(): string {
    let id: string;
    do {
      this.created += 1;
      id = `connection-${this.created}`;
    } while (this.find(id) !== undefined);
    return id;
  }

  private save(record: StoredConnection): void {
    const index = this.records.findIndex(
      (item) => item.connectionId === record.connectionId,
    );
    if (index >= 0) {
      this.records.splice(index, 1, record);
      return;
    }
    this.records.push(record);
  }

  private applySecret({ connectionId, secret }: SecretWrite): void {
    if (secret.kind === 'replace') {
      this.secrets.set(connectionId, secret.value);
    }
    if (secret.kind === 'remove') {
      this.secrets.delete(connectionId);
    }
  }
}
