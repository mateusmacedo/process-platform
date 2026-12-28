'use client';

import { useEffect, useRef, useState } from 'react';

import { SIGN_IN_PAGE } from '@/core/session/session-routes';
import type { SignInApi } from '@/shared/api/sign-in-api';
import type {
  PasswordResetResult,
  PasswordRule,
} from '@/shared/api/sign-in-contract';

import { ProviderPasswordNote } from '../provider-password-note';
import { defaultSignInApi } from '../sign-in-api-default';
import { SignInFrame } from '../sign-in-card';
import { SignInOptionsGate } from '../sign-in-options';
import { RequestCodeStep } from './request-code-step';
import { ResetPasswordStep } from './reset-password-step';

function PasswordChanged({
  otherSessionsEnded,
}: Readonly<PasswordResetResult>) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    ref.current?.focus();
  }, []);
  return (
    <>
      <div className="alert alert-success" ref={ref} role="alert" tabIndex={-1}>
        {otherSessionsEnded
          ? 'A senha mudou e as outras sessões foram encerradas.'
          : 'A senha mudou, mas não houve confirmação de que as outras sessões foram encerradas. Se você suspeita de acesso indevido, avise quem administra.'}
      </div>
      <a className="btn btn-primary" href={SIGN_IN_PAGE}>
        Entrar com a senha nova
      </a>
    </>
  );
}

interface RecoveryStepsProps {
  readonly api: SignInApi;
  readonly rule: PasswordRule;
}

// WHY: a conta e o código ficam só no estado do componente, para não irem ao endereço nem ao armazenamento.
function RecoverySteps({ api, rule }: Readonly<RecoveryStepsProps>) {
  const [account, setAccount] = useState<string | null>(null);
  const [changed, setChanged] = useState<PasswordResetResult | null>(null);

  if (changed !== null) {
    return <PasswordChanged {...changed} />;
  }
  return (
    <>
      {account === null ? (
        <RequestCodeStep api={api} onRequested={setAccount} />
      ) : (
        <ResetPasswordStep
          account={account}
          api={api}
          onReset={setChanged}
          rule={rule}
        />
      )}
      <p className="mt-3 mb-0">
        <a href={SIGN_IN_PAGE}>Voltar ao login</a>
      </p>
    </>
  );
}

export interface RecoverPasswordCardProps {
  readonly api?: SignInApi;
}

export function RecoverPasswordCard({
  api = defaultSignInApi,
}: Readonly<RecoverPasswordCardProps>) {
  return (
    <SignInFrame step="Recuperar a senha">
      <SignInOptionsGate api={api}>
        {({ mode, passwordRule }) =>
          mode === 'panel' ? (
            <RecoverySteps api={api} rule={passwordRule} />
          ) : (
            <ProviderPasswordNote />
          )
        }
      </SignInOptionsGate>
    </SignInFrame>
  );
}
