/** Uma pessoa como o `access` a guarda e a devolve (`PersonResponse`). */
export interface PersonRecord {
  readonly id: string;
  readonly name: string;
  readonly email: string;
  readonly active: boolean;
}

/** Quem está logado para o `access` (`GET /access/me`). */
export interface MeRecord extends PersonRecord {
  readonly platformAdmin: boolean;
}

export interface RoleRecord {
  readonly id: string;
  readonly name: string;
  readonly permissions: readonly string[];
  /** A revisão do registro, que as gravações conferem no `If-Match`; sem semente, `1`. */
  readonly revision?: number;
}

export type MemberStatus = 'active' | 'pending';

/** Os atributos de um membro no diretório do espaço: a chave e o valor. */
export type AttributesRecord = Readonly<Record<string, string>>;

export interface MemberRecord {
  readonly personId: string;
  readonly name: string;
  readonly email: string;
  readonly roles: readonly string[];
  readonly status: MemberStatus;
  readonly attributes: AttributesRecord;
  /** A revisão do registro, que as gravações conferem no `If-Match`; sem semente, `1`. */
  readonly revision?: number;
}

/** Um grupo (`group`), cargo (`position`) ou unidade (`unit`) do diretório, com o `personId` de cada pessoa. */
export interface GroupRecord {
  readonly id: string;
  readonly kind: string;
  readonly name: string;
  readonly members: readonly string[];
  /** A revisão do registro, que as gravações conferem no `If-Match`; sem semente, `1`. */
  readonly revision?: number;
}

export type NewGroup = Omit<GroupRecord, 'id' | 'revision'>;

export interface GroupChanges {
  readonly workspaceId: string;
  readonly groupId: string;
  readonly name: string;
  readonly members: readonly string[];
}

export interface AttributesChange {
  readonly workspaceId: string;
  readonly personId: string;
  readonly attributes: AttributesRecord;
}

/** O espaço como a pessoa logada o vê: as `permissions` são as dela nele, como o `access` as devolve. */
export interface WorkspaceRecord {
  readonly id: string;
  readonly name: string;
  readonly permissions: readonly string[];
  readonly roles: readonly RoleRecord[];
  readonly groups: readonly GroupRecord[];
  readonly members: readonly MemberRecord[];
  /** A revisão do registro, que as gravações conferem no `If-Match`; sem semente, `1`. */
  readonly revision?: number;
}

/** Uma recusa que o teste manda o `access` devolver em toda chamada de uma operação, até `recover`. */
export interface InjectedFailure {
  /** A operação do contrato como a chave dos handlers: `get /me`, `patch /workspaces/{id}`. */
  readonly operation: string;
  readonly status: number;
  readonly code: string;
  readonly message: string;
}

export interface ElsewhereRename {
  readonly workspaceId: string;
  readonly name: string;
}
