'use client';

import { useId, useState } from 'react';

import type { AgentProfile, ProfileData } from '@/shared/api/agent-contract';
import { CheckField } from '@/shared/ui/check-field';

import {
  type AgentDraft,
  type DraftProblems,
  withScope,
  withSource,
} from './agent-draft';
import { actionName } from './agent-texts';

export interface AgentScopeFieldsProps {
  readonly profile: AgentProfile;
  readonly draft: AgentDraft;
  readonly problems: DraftProblems;
  readonly disabled: boolean;
  readonly onChange: (draft: AgentDraft) => void;
}

interface ScopeOption {
  readonly id: string;
  readonly label: string;
  readonly hint: string;
  readonly checked: boolean;
  /** A escolha não pode ser marcada agora; o `hint` diz por quê. */
  readonly blocked?: boolean;
  readonly onChange: (checked: boolean) => void;
}

interface ScopeGroupProps {
  readonly legend: string;
  readonly problem?: string;
  readonly disabled: boolean;
  readonly options: readonly ScopeOption[];
}

function ScopeGroup({
  legend,
  problem,
  disabled,
  options,
}: Readonly<ScopeGroupProps>) {
  const baseId = useId();
  const problemId = `${baseId}-problem`;
  const described = (hint: string, hintId: string) => {
    const ids = [hint === '' ? '' : hintId, problem ? problemId : ''];
    return ids.filter(Boolean).join(' ') || undefined;
  };

  return (
    <fieldset className="mb-3">
      <legend className="fs-6">{legend}</legend>
      {options.map((option) => (
        <div key={option.id}>
          <CheckField
            checked={option.checked}
            describedBy={described(option.hint, `${baseId}-${option.id}`)}
            disabled={disabled || option.blocked}
            id={`${baseId}-${option.id}-check`}
            invalid={problem !== undefined}
            label={option.label}
            onChange={option.onChange}
          />
          {option.hint !== '' && (
            <p
              className="small text-body-secondary mb-2"
              id={`${baseId}-${option.id}`}
            >
              {option.hint}
            </p>
          )}
        </div>
      ))}
      {problem !== undefined && (
        <div className="invalid-feedback d-block" id={problemId}>
          {problem}
        </div>
      )}
    </fieldset>
  );
}

interface CitedData {
  readonly profile: AgentProfile;
  readonly data: ProfileData;
}

function sourceTitle({ profile, data }: CitedData): string {
  const source = profile.reads.find((one) => one.id === data.quotedFrom);
  return source?.title ?? data.quotedFrom ?? '';
}

/** Os dados e as ações do perfil escolhido; o recorte do cadastro só restringe o que o perfil já declara. */
export function AgentScopeFields({
  profile,
  draft,
  problems,
  disabled,
  onChange,
}: Readonly<AgentScopeFieldsProps>) {
  const [notice, setNotice] = useState('');

  const readOptions = profile.reads.map((data) => ({
    id: data.id,
    label: data.title,
    hint: data.description,
    checked: draft.reads.includes(data.id),
    onChange: (checked: boolean) => {
      const toggled = withSource({ draft, profile, source: data, checked });
      setNotice(toggled.notice);
      onChange(toggled.draft);
    },
  }));

  const writeOptions = profile.writes.map((data) => {
    const blocked =
      data.quotedFrom !== undefined && !draft.reads.includes(data.quotedFrom);
    const citation =
      data.quotedFrom === undefined
        ? data.description
        : `${data.description} Cita o que o agente lê em “${sourceTitle({ profile, data })}”; só pode ser marcado com esse dado marcado.`;
    return {
      id: data.id,
      label: data.title,
      hint: citation,
      checked: draft.writes.includes(data.id),
      blocked,
      onChange: (checked: boolean) =>
        onChange(withScope({ draft, scope: 'writes', id: data.id, checked })),
    };
  });

  const actionOptions = profile.actions.map((action) => ({
    id: action,
    label: actionName(action),
    hint: '',
    checked: draft.actions.includes(action),
    onChange: (checked: boolean) =>
      onChange(withScope({ draft, scope: 'actions', id: action, checked })),
  }));

  return (
    <>
      <ScopeGroup
        disabled={disabled}
        legend="O que o agente pode ler"
        options={readOptions}
        problem={problems.reads}
      />
      <ScopeGroup
        disabled={disabled}
        legend="O que o agente pode escrever"
        options={writeOptions}
        problem={problems.writes}
      />
      <output className="d-block small mb-3">{notice}</output>
      <ScopeGroup
        disabled={disabled}
        legend="O que o agente pode fazer"
        options={actionOptions}
        problem={problems.actions}
      />
    </>
  );
}
