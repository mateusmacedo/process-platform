'use client';

import { CForm } from '@coreui/react';
import { useEffect, useRef, useState } from 'react';

import {
  newPasswordPageUrl,
  panelPathOrHome,
  RECOVER_PASSWORD_PAGE,
} from '@/core/session/session-routes';
import type { SignInApi } from '@/shared/api/sign-in-api';
import type { SignInResult } from '@/shared/api/sign-in-contract';

import { AccountField } from './account-field';
import { FormError } from './form-error';
import { PasswordField } from './password-field';
import { SubmitButton } from './submit-button';
import { useSubmission } from './use-submission';

export interface PasswordSignInFormProps {
  readonly api: SignInApi;
  readonly returnTo: string | null;
  readonly navigate: (url: string) => void;
}

/** Usuário e senha; com a senha temporária, leva ao passo de definir a senha nova. */
export function PasswordSignInForm({
  api,
  returnTo,
  navigate,
}: Readonly<PasswordSignInFormProps>) {
  const [account, setAccount] = useState('');
  const [password, setPassword] = useState('');
  const accountRef = useRef<HTMLInputElement>(null);
  const { sending, failure, submit } = useSubmission();

  useEffect(() => {
    accountRef.current?.focus();
  }, []);

  function enter(result: SignInResult): void {
    if (result.status === 'new_password_required') {
      navigate(newPasswordPageUrl(returnTo));
      return;
    }
    navigate(panelPathOrHome(result.returnTo));
  }

  return (
    <CForm
      onSubmit={(event) =>
        submit({
          event,
          send: () =>
            api.signIn({
              account,
              password,
              returnTo: panelPathOrHome(returnTo),
            }),
          onSuccess: enter,
          onRefusal: () => setPassword(''),
        })
      }
    >
      <FormError failure={failure} />
      <AccountField
        inputRef={accountRef}
        onChange={setAccount}
        value={account}
      />
      <PasswordField
        autoComplete="current-password"
        label="Senha"
        onChange={setPassword}
        value={password}
      />
      <p className="text-end">
        <a href={RECOVER_PASSWORD_PAGE}>Esqueci a senha</a>
      </p>
      <SubmitButton label="Entrar" sending={sending} sendingLabel="Entrando…" />
    </CForm>
  );
}
