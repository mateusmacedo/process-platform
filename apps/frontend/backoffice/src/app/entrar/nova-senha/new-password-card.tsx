'use client';

import { CForm } from '@coreui/react';
import { useSearchParams } from 'next/navigation';
import { useEffect, useRef, useState } from 'react';

import { panelPathOrHome, signInPageUrl } from '@/core/session/session-routes';
import type { SignInApi } from '@/shared/api/sign-in-api';
import type { PasswordRule, SignInResult } from '@/shared/api/sign-in-contract';

import { FormError } from '../form-error';
import { loadPage } from '../navigation';
import { NewPasswordFields } from '../new-password-fields';
import { passwordChangeFailure } from '../password-change-failure';
import { newPasswordProblem } from '../password-rule';
import { ProviderPasswordNote } from '../provider-password-note';
import { defaultSignInApi } from '../sign-in-api-default';
import { SignInFrame } from '../sign-in-card';
import { SignInOptionsGate } from '../sign-in-options';
import { SubmitButton } from '../submit-button';
import { useSubmission } from '../use-submission';

interface NewPasswordFormProps {
  readonly api: SignInApi;
  readonly rule: PasswordRule;
  readonly returnTo: string | null;
  readonly navigate: (url: string) => void;
}

function NewPasswordForm({
  api,
  rule,
  returnTo,
  navigate,
}: Readonly<NewPasswordFormProps>) {
  const [password, setPassword] = useState('');
  const [repeated, setRepeated] = useState('');
  const passwordRef = useRef<HTMLInputElement>(null);
  const { sending, failure, submit } = useSubmission();

  useEffect(() => {
    passwordRef.current?.focus();
  }, []);

  function enter(result: SignInResult): void {
    if (result.status === 'signed_in') {
      navigate(panelPathOrHome(result.returnTo));
      return;
    }
    navigate(signInPageUrl(returnTo));
  }

  return (
    <CForm
      noValidate
      onSubmit={(event) =>
        submit({
          event,
          problem: () => newPasswordProblem({ rule, password, repeated }),
          send: () =>
            api.replacePassword({
              password,
              returnTo: panelPathOrHome(returnTo),
            }),
          onSuccess: enter,
          failureOf: passwordChangeFailure(signInPageUrl(returnTo)),
          onRefusal: () => {
            setPassword('');
            setRepeated('');
          },
        })
      }
    >
      <p className="text-body-secondary">
        A senha que você usou é temporária. Defina a sua para entrar.
      </p>
      <FormError failure={failure} />
      <NewPasswordFields
        onPasswordChange={setPassword}
        onRepeatedChange={setRepeated}
        password={password}
        passwordRef={passwordRef}
        repeated={repeated}
        rule={rule}
      />
      <SubmitButton
        label="Definir a senha e entrar"
        sending={sending}
        sendingLabel="Salvando…"
      />
    </CForm>
  );
}

export interface NewPasswordCardProps {
  readonly api?: SignInApi;
  readonly navigate?: (url: string) => void;
}

/** O primeiro acesso: troca a senha temporária antes de abrir qualquer tela do painel. */
export function NewPasswordCard({
  api = defaultSignInApi,
  navigate = loadPage,
}: Readonly<NewPasswordCardProps>) {
  const returnTo = useSearchParams().get('returnTo');
  return (
    <SignInFrame step="Definir a senha nova">
      <SignInOptionsGate api={api}>
        {({ mode, passwordRule }) =>
          mode === 'panel' ? (
            <NewPasswordForm
              api={api}
              navigate={navigate}
              returnTo={returnTo}
              rule={passwordRule}
            />
          ) : (
            <ProviderPasswordNote />
          )
        }
      </SignInOptionsGate>
      <p className="mt-3 mb-0">
        <a href={signInPageUrl(returnTo)}>Voltar ao login</a>
      </p>
    </SignInFrame>
  );
}
