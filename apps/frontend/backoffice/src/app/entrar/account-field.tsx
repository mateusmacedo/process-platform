'use client';

import { CFormInput, CFormLabel } from '@coreui/react';
import { type Ref, useId } from 'react';

const MAX_ACCOUNT_LENGTH = 254;

export interface AccountFieldProps {
  readonly value: string;
  readonly onChange: (value: string) => void;
  readonly inputRef?: Ref<HTMLInputElement>;
}

export function AccountField({
  value,
  onChange,
  inputRef,
}: Readonly<AccountFieldProps>) {
  const id = useId();
  return (
    <div className="mb-3 text-start">
      <CFormLabel htmlFor={id}>Usuário ou e-mail</CFormLabel>
      <CFormInput
        autoCapitalize="none"
        autoComplete="username"
        id={id}
        maxLength={MAX_ACCOUNT_LENGTH}
        onChange={(event) => onChange(event.target.value)}
        ref={inputRef}
        required
        spellCheck={false}
        value={value}
      />
    </div>
  );
}
