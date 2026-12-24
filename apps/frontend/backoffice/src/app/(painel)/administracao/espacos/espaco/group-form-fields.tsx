'use client';

import { CFormInput, CFormLabel, CFormSelect } from '@coreui/react';
import { type CSSProperties, useId } from 'react';

import {
  ACCESS_NAME_MAX_LENGTH,
  displayNameOf,
  GROUP_KINDS,
  GROUP_MAX_MEMBERS,
  type GroupKind,
  type WorkspaceMember,
} from '@/shared/api/access-contract';
import { GROUP_KIND_LABELS } from '@/shared/api/access-group-labels';
import { CheckField } from '@/shared/ui/check-field';

import { membersByName } from './directory-view';

/** O que a pessoa preenche: `people` são os `personId` marcados. */
export interface GroupFormDraft {
  readonly kind: GroupKind;
  readonly name: string;
  readonly people: ReadonlySet<string>;
}

export interface GroupFormFieldsProps {
  readonly draft: GroupFormDraft;
  /** Na edição o tipo não aparece: ele não muda depois de criado. */
  readonly editing: boolean;
  readonly members: readonly WorkspaceMember[];
  readonly nameProblem?: string;
  readonly onChange: (draft: GroupFormDraft) => void;
}

/** O tipo (só ao criar), o nome e as pessoas de um grupo, cargo ou unidade. */
export function GroupFormFields({
  draft,
  editing,
  members,
  nameProblem,
  onChange,
}: Readonly<GroupFormFieldsProps>) {
  const baseId = useId();
  const nameId = `${baseId}-name`;
  const nameProblemId = `${baseId}-name-problem`;
  const kindId = `${baseId}-kind`;

  const changeKind = (value: string) =>
    onChange({ ...draft, kind: value as GroupKind });

  return (
    <>
      {!editing && (
        <div className="mb-3">
          <CFormLabel htmlFor={kindId}>Tipo</CFormLabel>
          <CFormSelect
            id={kindId}
            onChange={(event) => changeKind(event.target.value)}
            value={draft.kind}
          >
            {GROUP_KINDS.map((kind) => (
              <option key={kind} value={kind}>
                {GROUP_KIND_LABELS[kind].singular}
              </option>
            ))}
          </CFormSelect>
        </div>
      )}
      <div className="mb-3">
        <CFormLabel htmlFor={nameId}>Nome</CFormLabel>
        <CFormInput
          aria-describedby={
            nameProblem === undefined ? undefined : nameProblemId
          }
          aria-invalid={nameProblem === undefined ? undefined : true}
          autoComplete="off"
          id={nameId}
          invalid={nameProblem !== undefined}
          maxLength={ACCESS_NAME_MAX_LENGTH}
          onChange={(event) => onChange({ ...draft, name: event.target.value })}
          value={draft.name}
        />
        {nameProblem !== undefined && (
          <div
            className="invalid-feedback d-block"
            id={nameProblemId}
            role="alert"
          >
            {nameProblem}
          </div>
        )}
      </div>
      <PeopleField
        members={members}
        onChange={(people) => onChange({ ...draft, people })}
        people={draft.people}
      />
    </>
  );
}

interface PeopleFieldProps {
  readonly members: readonly WorkspaceMember[];
  readonly people: ReadonlySet<string>;
  readonly onChange: (people: ReadonlySet<string>) => void;
}

/** WHY: um espaço pode ter centenas de membros; a lista rola dentro da janela para os botões não saírem da vista. */
const PEOPLE_LIST_STYLE: CSSProperties = { maxHeight: '40vh' };

function PeopleField({
  members,
  people,
  onChange,
}: Readonly<PeopleFieldProps>) {
  const baseId = useId();

  const toggle = (personId: string, checked: boolean) => {
    const next = new Set(people);
    if (checked) {
      next.add(personId);
    } else {
      next.delete(personId);
    }
    onChange(next);
  };

  if (members.length === 0) {
    return (
      <p className="text-body-secondary mb-0">
        Ninguém participa deste espaço ainda. Inclua as pessoas na aba Membros.
      </p>
    );
  }
  return (
    <fieldset>
      <legend className="fs-6">Pessoas</legend>
      <div
        className="border rounded overflow-auto px-3 py-2"
        style={PEOPLE_LIST_STYLE}
      >
        {membersByName(members).map((member) => (
          <CheckField
            checked={people.has(member.personId)}
            id={`${baseId}-${member.personId}`}
            key={member.personId}
            label={<PersonLabel member={member} />}
            onChange={(checked) => toggle(member.personId, checked)}
          />
        ))}
      </div>
      {people.size > GROUP_MAX_MEMBERS && (
        <div className="text-danger small mt-1" role="alert">
          Um grupo, cargo ou unidade tem até {GROUP_MAX_MEMBERS} pessoas.
        </div>
      )}
    </fieldset>
  );
}

interface PersonLabelProps {
  readonly member: WorkspaceMember;
}

function PersonLabel({ member }: Readonly<PersonLabelProps>) {
  return (
    <>
      {displayNameOf(member)}
      {member.name && member.email && (
        <span className="small text-body-secondary"> {member.email}</span>
      )}
      {member.status === 'pending' && (
        <span className="small text-body-secondary"> (convite pendente)</span>
      )}
    </>
  );
}
