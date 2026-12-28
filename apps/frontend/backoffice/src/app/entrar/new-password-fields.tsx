'use client';

import { type Ref, useId } from 'react';

import type { PasswordRule } from '@/shared/api/sign-in-contract';

import { PasswordField } from './password-field';
import { passwordRequirements } from './password-rule';

interface RequirementListProps {
  readonly id: string;
  readonly rule: PasswordRule;
  readonly password: string;
}

// WHY: o sinal e o texto escondido dizem o que falta sem depender só da cor.
function RequirementList({
  id,
  rule,
  password,
}: Readonly<RequirementListProps>) {
  return (
    <ul
      aria-label="Regra da senha"
      className="list-unstyled small text-start mb-3"
      id={id}
    >
      {passwordRequirements({ rule, password }).map(({ label, met }) => (
        <li
          className={met ? 'text-success-emphasis' : 'text-body-secondary'}
          key={label}
        >
          <span aria-hidden="true" className="me-2">
            {met ? '✓' : '○'}
          </span>
          {label}
          <span className="visually-hidden">
            {met ? ': atendido' : ': falta'}
          </span>
        </li>
      ))}
    </ul>
  );
}

export interface NewPasswordFieldsProps {
  readonly rule: PasswordRule;
  readonly password: string;
  readonly repeated: string;
  readonly onPasswordChange: (value: string) => void;
  readonly onRepeatedChange: (value: string) => void;
  readonly passwordRef?: Ref<HTMLInputElement>;
}

/** A senha nova, a regra marcada item a item e a repetição. */
export function NewPasswordFields({
  rule,
  password,
  repeated,
  onPasswordChange,
  onRepeatedChange,
  passwordRef,
}: Readonly<NewPasswordFieldsProps>) {
  const ruleId = useId();
  return (
    <>
      <PasswordField
        autoComplete="new-password"
        describedBy={ruleId}
        inputRef={passwordRef}
        label="Senha nova"
        onChange={onPasswordChange}
        value={password}
      />
      <RequirementList id={ruleId} password={password} rule={rule} />
      <PasswordField
        autoComplete="new-password"
        label="Repita a senha nova"
        onChange={onRepeatedChange}
        value={repeated}
      />
    </>
  );
}
