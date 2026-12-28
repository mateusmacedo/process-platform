'use client';

import { CForm } from '@coreui/react';
import { useEffect, useRef, useState } from 'react';

import type { SignInApi } from '@/shared/api/sign-in-api';

import { AccountField } from '../account-field';
import { FormError } from '../form-error';
import { SubmitButton } from '../submit-button';
import { useSubmission } from '../use-submission';

export interface RequestCodeStepProps {
  readonly api: SignInApi;
  readonly onRequested: (account: string) => void;
}

export function RequestCodeStep({
  api,
  onRequested,
}: Readonly<RequestCodeStepProps>) {
  const [account, setAccount] = useState('');
  const accountRef = useRef<HTMLInputElement>(null);
  const { sending, failure, submit } = useSubmission();

  useEffect(() => {
    accountRef.current?.focus();
  }, []);

  return (
    <CForm
      onSubmit={(event) =>
        submit({
          event,
          send: () => api.requestResetCode(account),
          onSuccess: () => onRequested(account),
        })
      }
    >
      <p className="text-body-secondary">
        Informe a sua conta para receber um código por e-mail.
      </p>
      <FormError failure={failure} />
      <AccountField
        inputRef={accountRef}
        onChange={setAccount}
        value={account}
      />
      <SubmitButton
        label="Enviar o código"
        sending={sending}
        sendingLabel="Enviando…"
      />
    </CForm>
  );
}
