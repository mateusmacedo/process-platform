'use client';

import { CButton, CFormInput, CFormLabel, CInputGroup } from '@coreui/react';
import { type Ref, useId, useState } from 'react';

const MAX_PASSWORD_LENGTH = 256;

export interface PasswordFieldProps {
  readonly label: string;
  readonly value: string;
  readonly onChange: (value: string) => void;
  readonly autoComplete: 'current-password' | 'new-password';
  readonly describedBy?: string;
  readonly inputRef?: Ref<HTMLInputElement>;
}

/** Campo de senha com o botão que mostra o que foi digitado. */
export function PasswordField({
  label,
  value,
  onChange,
  autoComplete,
  describedBy,
  inputRef,
}: Readonly<PasswordFieldProps>) {
  const id = useId();
  const [visible, setVisible] = useState(false);
  return (
    <div className="mb-3 text-start">
      <CFormLabel htmlFor={id}>{label}</CFormLabel>
      <CInputGroup>
        <CFormInput
          aria-describedby={describedBy}
          autoCapitalize="none"
          autoComplete={autoComplete}
          id={id}
          maxLength={MAX_PASSWORD_LENGTH}
          onChange={(event) => onChange(event.target.value)}
          ref={inputRef}
          required
          spellCheck={false}
          type={visible ? 'text' : 'password'}
          value={value}
        />
        <CButton
          aria-controls={id}
          aria-label={`Mostrar o campo ${label}`}
          aria-pressed={visible}
          color="secondary"
          onClick={() => setVisible(!visible)}
          type="button"
          variant="outline"
        >
          {visible ? 'Ocultar' : 'Mostrar'}
        </CButton>
      </CInputGroup>
    </div>
  );
}
