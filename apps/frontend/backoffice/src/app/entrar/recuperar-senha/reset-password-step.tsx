'use client';

import { CButton, CForm, CFormInput, CFormLabel } from '@coreui/react';
import { useEffect, useId, useRef, useState } from 'react';

import { SIGN_IN_PAGE } from '@/core/session/session-routes';
import type { SignInApi } from '@/shared/api/sign-in-api';
import type {
  PasswordResetResult,
  PasswordRule,
} from '@/shared/api/sign-in-contract';

import { FormError } from '../form-error';
import { NewPasswordFields } from '../new-password-fields';
import { passwordChangeFailure } from '../password-change-failure';
import { newPasswordProblem } from '../password-rule';
import { SubmitButton } from '../submit-button';
import { useSubmission } from '../use-submission';

const MAX_CODE_LENGTH = 32;

interface CodeFieldProps {
  readonly value: string;
  readonly onChange: (value: string) => void;
}

function CodeField({ value, onChange }: Readonly<CodeFieldProps>) {
  const id = useId();
  const ref = useRef<HTMLInputElement>(null);
  useEffect(() => {
    ref.current?.focus();
  }, []);
  return (
    <div className="mb-3 text-start">
      <CFormLabel htmlFor={id}>Código</CFormLabel>
      <CFormInput
        autoComplete="one-time-code"
        id={id}
        inputMode="numeric"
        maxLength={MAX_CODE_LENGTH}
        onChange={(event) => onChange(event.target.value)}
        ref={ref}
        required
        value={value}
      />
    </div>
  );
}

interface ResendCodeProps {
  readonly api: SignInApi;
  readonly account: string;
}

function ResendCode({ api, account }: Readonly<ResendCodeProps>) {
  const [resent, setResent] = useState(false);
  const { sending, failure, submit, clear } = useSubmission();

  function confirm(): void {
    clear();
    setResent(true);
  }

  return (
    <>
      <CButton
        color="link"
        disabled={sending}
        onClick={(event) => {
          setResent(false);
          submit({
            event,
            send: () => api.requestResetCode(account),
            onSuccess: confirm,
          });
        }}
        type="button"
      >
        Reenviar o código
      </CButton>
      <FormError failure={failure} />
      <p className="small text-body-secondary mb-0" role="status">
        {resent ? 'Pedimos um novo código. Confira o e-mail.' : ''}
      </p>
    </>
  );
}

export interface ResetPasswordStepProps {
  readonly api: SignInApi;
  readonly rule: PasswordRule;
  readonly account: string;
  readonly onReset: (result: PasswordResetResult) => void;
}

/** O código recebido e a senha nova, com o pedido de outro código. */
export function ResetPasswordStep({
  api,
  rule,
  account,
  onReset,
}: Readonly<ResetPasswordStepProps>) {
  const [code, setCode] = useState('');
  const [password, setPassword] = useState('');
  const [repeated, setRepeated] = useState('');
  const { sending, failure, submit } = useSubmission();

  function problem(): string | null {
    if (code.trim() === '') {
      return 'Digite o código que chegou no e-mail.';
    }
    return newPasswordProblem({ rule, password, repeated });
  }

  function clearPasswords(): void {
    setPassword('');
    setRepeated('');
  }

  return (
    <>
      <CForm
        noValidate
        onSubmit={(event) =>
          submit({
            event,
            problem,
            send: () => api.resetPassword({ account, code, password }),
            onSuccess: onReset,
            failureOf: passwordChangeFailure(SIGN_IN_PAGE),
            onRefusal: clearPasswords,
          })
        }
      >
        <p className="text-body-secondary">
          Se houver uma conta com esse usuário, o código chega no e-mail dela em
          instantes.
        </p>
        <p className="small text-body-secondary">
          Quem recebeu um convite e ainda não trocou a senha temporária entra
          com ela, em vez de recuperar.
        </p>
        <FormError failure={failure} />
        <CodeField onChange={setCode} value={code} />
        <NewPasswordFields
          onPasswordChange={setPassword}
          onRepeatedChange={setRepeated}
          password={password}
          repeated={repeated}
          rule={rule}
        />
        <SubmitButton
          label="Trocar a senha"
          sending={sending}
          sendingLabel="Trocando…"
        />
      </CForm>
      <ResendCode account={account} api={api} />
    </>
  );
}
