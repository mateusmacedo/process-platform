import type { PasswordRule } from '@/shared/api/sign-in-contract';

export interface PasswordRequirement {
  readonly label: string;
  readonly met: boolean;
}

// NOTE: os símbolos que o BFF e o provedor aceitam, entre eles o espaço; as classes de letra e número são só ASCII.
const SYMBOL = /[\^$*.[\]{}()?\-"!@#%&/\\,><':;|_~`+= ]/;

interface CharacterRequirement {
  readonly key: 'lowercase' | 'uppercase' | 'number' | 'symbol';
  readonly label: string;
  readonly pattern: RegExp;
}

const CHARACTER_REQUIREMENTS: readonly CharacterRequirement[] = [
  { key: 'lowercase', label: 'Uma letra minúscula', pattern: /[a-z]/ },
  { key: 'uppercase', label: 'Uma letra maiúscula', pattern: /[A-Z]/ },
  { key: 'number', label: 'Um número', pattern: /\d/ },
  { key: 'symbol', label: 'Um símbolo, como ! ou @', pattern: SYMBOL },
];

export interface PasswordCheck {
  readonly rule: PasswordRule;
  readonly password: string;
}

export function passwordRequirements({
  rule,
  password,
}: PasswordCheck): readonly PasswordRequirement[] {
  const requirements: PasswordRequirement[] = [
    {
      label: `Pelo menos ${rule.minLength} caracteres`,
      met: [...password].length >= rule.minLength,
    },
  ];
  for (const { key, label, pattern } of CHARACTER_REQUIREMENTS) {
    if (rule[key]) {
      requirements.push({ label, met: pattern.test(password) });
    }
  }
  if (password.startsWith(' ') || password.endsWith(' ')) {
    requirements.push({ label: 'Sem espaço no começo nem no fim', met: false });
  }
  return requirements;
}

export interface NewPasswordCheck extends PasswordCheck {
  readonly repeated: string;
}

/** Por que o par de senhas ainda não pode ser enviado, ou `null`. */
export function newPasswordProblem({
  rule,
  password,
  repeated,
}: NewPasswordCheck): string | null {
  const requirements = passwordRequirements({ rule, password });
  if (requirements.some(({ met }) => !met)) {
    return 'A senha nova ainda não cumpre a regra abaixo do campo.';
  }
  if (password !== repeated) {
    return 'As duas senhas não são iguais. Digite a mesma nos dois campos.';
  }
  return null;
}
