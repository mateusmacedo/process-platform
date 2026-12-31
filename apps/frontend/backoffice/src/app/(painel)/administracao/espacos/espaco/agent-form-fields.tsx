'use client';

import type { WorkspaceMember } from '@/shared/api/access-contract';
import { ACCESS_NAME_MAX_LENGTH } from '@/shared/api/access-contract';
import {
  AGENT_PROVIDERS,
  type AgentProfile,
  type AgentProvider,
} from '@/shared/api/agent-contract';
import { TextField } from '@/shared/ui/text-fields';

import {
  type AgentDraft,
  chosenProfile,
  type DraftProblems,
  profileKey,
  withProfile,
} from './agent-draft';
import { AgentScopeFields } from './agent-scope-fields';
import { AgentSelectField } from './agent-select-field';
import { memberName, PROVIDER_NAMES } from './agent-texts';

export interface AgentFormFieldsProps {
  readonly draft: AgentDraft;
  readonly problems: DraftProblems;
  readonly profiles: readonly AgentProfile[];
  readonly members: readonly WorkspaceMember[];
  readonly disabled: boolean;
  readonly onChange: (draft: AgentDraft) => void;
}

/** Os campos do cadastro do agente; a escolha do perfil mostra o que ele faz e só o que ele permite. */
export function AgentFormFields({
  draft,
  problems,
  profiles,
  members,
  disabled,
  onChange,
}: Readonly<AgentFormFieldsProps>) {
  const profile = chosenProfile({ profiles, reference: draft.profile });
  const eligible = members.filter((member) => member.status === 'active');
  const outsider =
    draft.supervisorId !== '' &&
    !eligible.some((member) => member.personId === draft.supervisorId);
  const current = members.find(
    (member) => member.personId === draft.supervisorId,
  );

  return (
    <>
      <TextField
        label="Nome do agente"
        maxLength={ACCESS_NAME_MAX_LENGTH}
        onChange={(name) => onChange({ ...draft, name })}
        problem={problems.name}
        value={draft.name}
      />
      <AgentSelectField
        disabled={disabled}
        label="Supervisora"
        onChange={(supervisorId) => onChange({ ...draft, supervisorId })}
        problem={problems.supervisorId}
        prompt="Escolha quem supervisiona"
        value={draft.supervisorId}
      >
        {outsider && (
          <option value={draft.supervisorId}>
            {current ? memberName(current) : 'A supervisora atual'} (não é
            membro ativo do espaço)
          </option>
        )}
        {eligible.map((member) => (
          <option key={member.personId} value={member.personId}>
            {memberName(member)}
          </option>
        ))}
      </AgentSelectField>
      <AgentSelectField
        disabled={disabled}
        label="Fornecedor do modelo"
        onChange={(provider) =>
          onChange({ ...draft, provider: provider as AgentProvider | '' })
        }
        problem={problems.provider}
        prompt="Escolha o fornecedor"
        value={draft.provider}
      >
        {AGENT_PROVIDERS.map((provider) => (
          <option key={provider} value={provider}>
            {PROVIDER_NAMES[provider]}
          </option>
        ))}
      </AgentSelectField>
      <AgentSelectField
        disabled={disabled}
        label="Perfil"
        onChange={(key) => {
          const next = profiles.find((one) => profileKey(one) === key) ?? null;
          onChange(withProfile({ draft, profile: next }));
        }}
        problem={problems.profile}
        prompt="Escolha o perfil"
        value={draft.profile === null ? '' : profileKey(draft.profile)}
      >
        {profiles.map((one) => (
          <option key={profileKey(one)} value={profileKey(one)}>
            {one.title}, versão {one.version}
          </option>
        ))}
      </AgentSelectField>
      {profile !== null && (
        <>
          <p className="mb-1">{profile.description}</p>
          <p className="small text-body-secondary">
            Objetivo: {profile.objective}
          </p>
          <AgentScopeFields
            disabled={disabled}
            draft={draft}
            key={profileKey(profile)}
            onChange={onChange}
            problems={problems}
            profile={profile}
          />
        </>
      )}
    </>
  );
}
