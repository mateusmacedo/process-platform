'use client';

import { CFormLabel, CFormSelect } from '@coreui/react';
import { type ReactNode, useId } from 'react';

export interface AgentSelectFieldProps {
  readonly label: string;
  readonly value: string;
  readonly onChange: (value: string) => void;
  /** O texto da opção vazia, que pede a escolha. */
  readonly prompt: string;
  readonly problem?: string;
  readonly disabled?: boolean;
  /** As `<option>` das escolhas. */
  readonly children: ReactNode;
}

/** Rótulo, lista de escolha e o motivo da recusa, apontado pela lista. */
export function AgentSelectField({
  label,
  value,
  onChange,
  prompt,
  problem,
  disabled,
  children,
}: Readonly<AgentSelectFieldProps>) {
  const id = useId();
  const noteId = `${id}-note`;

  return (
    <div className="mb-3">
      <CFormLabel htmlFor={id}>{label}</CFormLabel>
      <CFormSelect
        aria-describedby={problem === undefined ? undefined : noteId}
        aria-invalid={problem === undefined ? undefined : true}
        disabled={disabled}
        id={id}
        invalid={problem !== undefined}
        onChange={(event) => onChange(event.target.value)}
        value={value}
      >
        <option value="">{prompt}</option>
        {children}
      </CFormSelect>
      {problem !== undefined && (
        <div className="invalid-feedback d-block" id={noteId}>
          {problem}
        </div>
      )}
    </div>
  );
}
