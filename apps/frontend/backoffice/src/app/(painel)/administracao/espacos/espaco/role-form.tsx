'use client';

import { CFormInput, CFormLabel } from '@coreui/react';
import { useId } from 'react';
import { ACCESS_NAME_MAX_LENGTH } from '@/shared/api/access-contract';
import type { RoleDraft } from '@/shared/api/access-roles-api';
import {
  permissionHint,
  permissionLabel,
} from '@/shared/api/permission-labels';
import { CheckField } from '@/shared/ui/check-field';

export interface RoleFormProps {
  readonly catalog: readonly string[];
  readonly draft: RoleDraft;
  readonly onChange: (draft: RoleDraft) => void;
}

/** O papel é válido com nome e ao menos uma permissão, como o `access` exige. */
export function isCompleteRole(draft: RoleDraft): boolean {
  return draft.name.trim() !== '' && draft.permissions.length > 0;
}

/** Nome do papel e as permissões do catálogo que ele concede. */
export function RoleForm({
  catalog,
  draft,
  onChange,
}: Readonly<RoleFormProps>) {
  const baseId = useId();

  const toggle = (code: string, checked: boolean) => {
    const others = draft.permissions.filter((granted) => granted !== code);
    const permissions = checked ? [...others, code] : others;
    onChange({ ...draft, permissions });
  };

  return (
    <>
      <CFormLabel htmlFor={`${baseId}-name`}>Nome do papel</CFormLabel>
      <CFormInput
        className="mb-3"
        id={`${baseId}-name`}
        maxLength={ACCESS_NAME_MAX_LENGTH}
        onChange={(event) => onChange({ ...draft, name: event.target.value })}
        value={draft.name}
      />
      <fieldset>
        <legend className="fs-6">Permissões</legend>
        <div className="row row-cols-1 row-cols-md-2">
          {catalog.map((code) => (
            <div className="col" key={code}>
              <CheckField
                checked={draft.permissions.includes(code)}
                describedBy={permissionHint(code) && `${baseId}-${code}-hint`}
                id={`${baseId}-${code}`}
                label={permissionLabel(code)}
                onChange={(checked) => toggle(code, checked)}
              />
              {permissionHint(code) && (
                <p
                  className="small text-body-secondary mb-2"
                  id={`${baseId}-${code}-hint`}
                >
                  {permissionHint(code)}
                </p>
              )}
            </div>
          ))}
        </div>
      </fieldset>
    </>
  );
}
