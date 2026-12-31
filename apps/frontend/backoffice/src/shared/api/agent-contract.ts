import {
  isCount,
  isFilledText,
  isRecord,
  optionalText,
} from '@/shared/process/stored-values';

/** Os fornecedores de modelo que o cadastro do agente aceita. */
export const AGENT_PROVIDERS = ['anthropic', 'openai'] as const;

export type AgentProvider = (typeof AGENT_PROVIDERS)[number];

export type AgentStatus = 'active' | 'suspended';

/** Se a supervisora pode supervisionar: o convite pendente, a conta desativada e a saída do espaço a impedem. */
export const SUPERVISOR_STATUSES = [
  'active',
  'pending',
  'inactive',
  'absent',
] as const;

export type SupervisorStatus = (typeof SUPERVISOR_STATUSES)[number];

/** Um dado do perfil, por nome lógico; `quotedFrom` é o dado lido que o escrito cita. */
export interface ProfileData {
  readonly id: string;
  readonly title: string;
  readonly description: string;
  readonly type: string;
  readonly quotedFrom?: string;
}

export interface ProfileReference {
  readonly name: string;
  readonly version: number;
}

/** Uma versão do catálogo de perfis: o que o agente faz e o que pode ler, escrever e fazer. */
export interface AgentProfile extends ProfileReference {
  readonly title: string;
  readonly description: string;
  readonly objective: string;
  readonly capability: string;
  readonly reads: readonly ProfileData[];
  readonly writes: readonly ProfileData[];
  readonly actions: readonly string[];
}

export interface AgentProfileSummary extends ProfileReference {
  readonly title: string;
}

/** O agente como quem participa do espaço o vê. */
export interface AgentSummary {
  readonly id: string;
  readonly name: string;
  readonly status: AgentStatus;
  readonly supervisorStatus: SupervisorStatus;
  readonly profile: AgentProfileSummary;
  readonly reads: readonly string[];
  readonly writes: readonly string[];
  readonly actions: readonly string[];
}

/** O cadastro completo, que só quem tem `workspace:manage` lê. */
export interface Agent extends AgentSummary {
  readonly supervisorId: string;
  readonly provider: AgentProvider;
  readonly revision: number;
}

/** O que o cadastro grava: o registro inteiro, sem a situação, que o `access` decide. */
export interface AgentRegistration {
  readonly name: string;
  readonly supervisorId: string;
  readonly profile: ProfileReference;
  readonly provider: AgentProvider;
  readonly reads: readonly string[];
  readonly writes: readonly string[];
  readonly actions: readonly string[];
}

/** A chave do recurso no espaço. */
export interface AgentOperators {
  readonly enabled: boolean;
  readonly revision: number;
}

type Reader<T> = (value: unknown) => T | null;

function every<T>(value: unknown, read: Reader<T>): T[] | null {
  if (!Array.isArray(value)) {
    return null;
  }
  const items: T[] = [];
  for (const entry of value) {
    const item = read(entry);
    if (item === null) {
      return null;
    }
    items.push(item);
  }
  return items;
}

function itemsOf<T>(value: unknown, read: Reader<T>): T[] | null {
  return isRecord(value) ? every(value.items, read) : null;
}

const toText: Reader<string> = (value) => (isFilledText(value) ? value : null);

function toProfileData(value: unknown): ProfileData | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  const { title, description, type } = value;
  if (!isFilledText(title) || !isFilledText(type)) {
    return null;
  }
  return {
    id: value.id,
    title,
    description: optionalText(description) ?? '',
    type,
    quotedFrom: optionalText(value.quotedFrom),
  };
}

function toProfileSummary(value: unknown): AgentProfileSummary | null {
  if (!isRecord(value) || !isFilledText(value.name)) {
    return null;
  }
  const { version, title } = value;
  if (!isCount(version) || !isFilledText(title)) {
    return null;
  }
  return { name: value.name, version, title };
}

function toProfile(value: unknown): AgentProfile | null {
  const summary = toProfileSummary(value);
  if (summary === null || !isRecord(value)) {
    return null;
  }
  const reads = every(value.reads, toProfileData);
  const writes = every(value.writes, toProfileData);
  const actions = every(value.actions, toText);
  if (reads === null || writes === null || actions === null) {
    return null;
  }
  return {
    ...summary,
    description: optionalText(value.description) ?? '',
    objective: optionalText(value.objective) ?? '',
    capability: optionalText(value.capability) ?? '',
    reads,
    writes,
    actions,
  };
}

export function toAgentProfiles(value: unknown): AgentProfile[] | null {
  return itemsOf(value, toProfile);
}

function statusOf(value: unknown): AgentStatus | null {
  return value === 'active' || value === 'suspended' ? value : null;
}

export function toAgentSummary(value: unknown): AgentSummary | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  const status = statusOf(value.status);
  const supervisorStatus = SUPERVISOR_STATUSES.find(
    (one) => one === value.supervisorStatus,
  );
  const profile = toProfileSummary(value.profile);
  const reads = every(value.reads, toText);
  const writes = every(value.writes, toText);
  const actions = every(value.actions, toText);
  if (!isFilledText(value.name) || status === null || profile === null) {
    return null;
  }
  if (reads === null || writes === null || actions === null) {
    return null;
  }
  if (supervisorStatus === undefined) {
    return null;
  }
  const { id, name } = value;
  return {
    id,
    name,
    status,
    supervisorStatus,
    profile,
    reads,
    writes,
    actions,
  };
}

export function toAgentSummaries(value: unknown): AgentSummary[] | null {
  return itemsOf(value, toAgentSummary);
}

export function toAgent(value: unknown): Agent | null {
  const summary = toAgentSummary(value);
  if (summary === null || !isRecord(value)) {
    return null;
  }
  const { supervisorId, revision } = value;
  const provider = AGENT_PROVIDERS.find((one) => one === value.provider);
  if (!isFilledText(supervisorId) || provider === undefined) {
    return null;
  }
  if (!isCount(revision)) {
    return null;
  }
  return { ...summary, supervisorId, provider, revision };
}

export function toAgentOperators(value: unknown): AgentOperators | null {
  if (!isRecord(value) || typeof value.enabled !== 'boolean') {
    return null;
  }
  const { enabled, revision } = value;
  return isCount(revision) ? { enabled, revision } : null;
}
