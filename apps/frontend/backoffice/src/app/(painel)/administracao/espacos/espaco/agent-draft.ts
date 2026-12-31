import type {
  Agent,
  AgentProfile,
  AgentProvider,
  AgentRegistration,
  ProfileData,
  ProfileReference,
} from '@/shared/api/agent-contract';
import type { ProblemField } from '@/shared/api/problem';

/** O que a pessoa preenche no formulário do agente. */
export interface AgentDraft {
  readonly name: string;
  readonly supervisorId: string;
  readonly profile: ProfileReference | null;
  readonly provider: AgentProvider | '';
  readonly reads: readonly string[];
  readonly writes: readonly string[];
  readonly actions: readonly string[];
}

/** A escolha de um dado ou de uma ação do perfil. */
export type ScopeKey = 'reads' | 'writes' | 'actions';

export type DraftField = keyof AgentDraft;

export type DraftProblems = Partial<Record<DraftField, string>>;

export const EMPTY_DRAFT: AgentDraft = {
  name: '',
  supervisorId: '',
  profile: null,
  provider: '',
  reads: [],
  writes: [],
  actions: [],
};

export function draftOf(agent: Agent): AgentDraft {
  const { name, supervisorId, provider, reads, writes, actions } = agent;
  const profile = {
    name: agent.profile.name,
    version: agent.profile.version,
  };
  return { name, supervisorId, profile, provider, reads, writes, actions };
}

export function profileKey({ name, version }: ProfileReference): string {
  return `${name}@${version}`;
}

export interface ProfileChoice {
  readonly profiles: readonly AgentProfile[];
  readonly reference: ProfileReference | null;
}

export function chosenProfile({
  profiles,
  reference,
}: ProfileChoice): AgentProfile | null {
  if (reference === null) {
    return null;
  }
  const key = profileKey(reference);
  return profiles.find((profile) => profileKey(profile) === key) ?? null;
}

export interface ProfileChange {
  readonly draft: AgentDraft;
  readonly profile: AgentProfile | null;
}

/** Trocar de perfil ou de versão zera o recorte: os dados e as ações são do perfil escolhido. */
export function withProfile({ draft, profile }: ProfileChange): AgentDraft {
  const reference =
    profile === null ? null : { name: profile.name, version: profile.version };
  return {
    ...draft,
    profile: reference,
    reads: [],
    writes: [],
    actions: [],
  };
}

export interface ScopeToggle {
  readonly draft: AgentDraft;
  readonly scope: ScopeKey;
  readonly id: string;
  readonly checked: boolean;
}

function toggled({ draft, scope, id, checked }: ScopeToggle) {
  const others = draft[scope].filter((one) => one !== id);
  return checked ? [...others, id] : others;
}

export function withScope(toggle: ScopeToggle): AgentDraft {
  return { ...toggle.draft, [toggle.scope]: toggled(toggle) };
}

export interface SourceToggle {
  readonly draft: AgentDraft;
  readonly profile: AgentProfile;
  readonly source: ProfileData;
  readonly checked: boolean;
}

export interface SourceToggled {
  readonly draft: AgentDraft;
  /** O aviso das citações desmarcadas junto com a fonte; vazio quando nenhuma saiu. */
  readonly notice: string;
}

/** O dado que cita uma fonte só vale com a fonte lida: desmarcar a fonte desmarca a citação. */
export function withSource({
  draft,
  profile,
  source,
  checked,
}: SourceToggle): SourceToggled {
  const next = withScope({ draft, scope: 'reads', id: source.id, checked });
  const dropped = checked
    ? []
    : profile.writes.filter(
        (data) =>
          data.quotedFrom === source.id && next.writes.includes(data.id),
      );
  if (dropped.length === 0) {
    return { draft: next, notice: '' };
  }
  const writes = next.writes.filter(
    (id) => !dropped.some((data) => data.id === id),
  );
  const titles = dropped.map((data) => `“${data.title}”`).join(', ');
  const notice = `${titles} saiu do que o agente escreve, porque cita “${source.title}”, que ele deixou de ler.`;
  return { draft: { ...next, writes }, notice };
}

const REQUIRED_TEXT: Readonly<Record<DraftField, string>> = {
  name: 'Informe o nome do agente.',
  supervisorId: 'Escolha quem supervisiona o agente.',
  profile: 'Escolha o perfil.',
  provider: 'Escolha o fornecedor do modelo.',
  reads: 'Marque ao menos um dado para o agente ler.',
  writes: 'Marque ao menos um dado para o agente escrever.',
  actions: 'Marque ao menos uma ação.',
};

const FIELDS = Object.keys(REQUIRED_TEXT) as DraftField[];

function isEmpty(value: AgentDraft[DraftField]): boolean {
  if (value === null) {
    return true;
  }
  if (typeof value === 'string') {
    return value.trim() === '';
  }
  return Array.isArray(value) && value.length === 0;
}

/** O que falta preencher; sem perfil, o recorte ainda não é cobrado. */
export function missingIn(draft: AgentDraft): DraftProblems {
  const problems: DraftProblems = {};
  for (const field of FIELDS) {
    const scope =
      field === 'reads' || field === 'writes' || field === 'actions';
    if (isEmpty(draft[field]) && !(scope && draft.profile === null)) {
      problems[field] = REQUIRED_TEXT[field];
    }
  }
  return problems;
}

/** Os campos que o `access` recusou, no campo do formulário que cada um é. */
export function refusedIn(fields: readonly ProblemField[]): DraftProblems {
  const problems: DraftProblems = {};
  for (const { name, message } of fields) {
    const field = FIELDS.find((one) => one === name);
    if (field !== undefined) {
      problems[field] = message || REQUIRED_TEXT[field];
    }
  }
  return problems;
}

/** O pedido de um rascunho completo; `null` enquanto faltar algo. */
export function registrationOf(draft: AgentDraft): AgentRegistration | null {
  const { profile, provider, supervisorId, reads, writes, actions } = draft;
  if (Object.keys(missingIn(draft)).length > 0) {
    return null;
  }
  if (profile === null || provider === '') {
    return null;
  }
  const name = draft.name.trim();
  return { name, supervisorId, profile, provider, reads, writes, actions };
}
