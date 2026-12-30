import { CButton, CFormInput } from '@coreui/react';
import { useId, useState } from 'react';
import { useFormGuard } from '@/core/session/use-form-guard';
import type { EventDefinitionType } from '../model/declarations';
import { EVENT_TYPE_SPECS } from '../model/event-types';

export interface NewDeclaration {
  readonly name: string;
  readonly code: string;
}

export interface NewDeclarationFormProps {
  readonly type: EventDefinitionType;
  /** O evento de lançamento só leva a declaração que tem código, nos tipos que o têm. */
  readonly codeRequired: boolean;
  readonly onCreate: (declaration: NewDeclaration) => void;
  readonly onCancel: () => void;
}

/** A declaração nova, criada sem sair das propriedades do evento; a estrutura dela se escolhe em Definições. */
export function NewDeclarationForm({
  type,
  codeRequired,
  onCreate,
  onCancel,
}: Readonly<NewDeclarationFormProps>) {
  const nameId = useId();
  const codeId = useId();
  const [name, setName] = useState('');
  const [code, setCode] = useState('');
  useFormGuard({ value: [name, code] });
  const spec = EVENT_TYPE_SPECS[type];
  const hasCode = spec.codeMember !== undefined;
  const needsCode = hasCode && codeRequired;
  const complete = name.trim() !== '' && (!needsCode || code.trim() !== '');
  return (
    <fieldset className="border rounded p-2 mt-1">
      <legend className="fs-6 float-none w-auto px-1 mb-0">
        {spec.draftLegend}
      </legend>
      <CFormInput
        id={nameId}
        label={spec.draftNameLabel}
        size="sm"
        className="mb-2"
        required
        value={name}
        onChange={(event) => setName(event.target.value)}
      />
      {hasCode ? (
        <CFormInput
          id={codeId}
          label={needsCode ? 'Código' : 'Código (opcional)'}
          size="sm"
          className="mb-2 font-monospace"
          required={needsCode}
          value={code}
          onChange={(event) => setCode(event.target.value)}
        />
      ) : null}
      <div className="d-flex gap-2">
        <CButton
          color="primary"
          size="sm"
          disabled={!complete}
          onClick={() => onCreate({ name, code })}
        >
          Criar e usar
        </CButton>
        <CButton color="secondary" variant="ghost" size="sm" onClick={onCancel}>
          Cancelar
        </CButton>
      </div>
    </fieldset>
  );
}
