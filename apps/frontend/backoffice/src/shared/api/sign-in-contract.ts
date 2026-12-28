import { isRecord } from '@/shared/process/stored-values';

/** Quem cuida da senha: a tela do painel ou a página do provedor de identidade. */
export type SignInMode = 'panel' | 'provider';

/** O que o provedor cobra de uma senha nova. */
export interface PasswordRule {
  readonly minLength: number;
  readonly lowercase: boolean;
  readonly uppercase: boolean;
  readonly number: boolean;
  readonly symbol: boolean;
}

export interface SignInOptions {
  readonly mode: SignInMode;
  readonly passwordRule: PasswordRule;
}

export type SignInResult =
  | { readonly status: 'signed_in'; readonly returnTo: string }
  | { readonly status: 'new_password_required' };

export interface PasswordResetResult {
  /** `false` quando a senha mudou, mas o provedor não confirmou o fim das outras sessões. */
  readonly otherSessionsEnded: boolean;
}

export function readPasswordResetResult(
  body: unknown,
): PasswordResetResult | null {
  if (!isRecord(body) || typeof body.otherSessionsEnded !== 'boolean') {
    return null;
  }
  return { otherSessionsEnded: body.otherSessionsEnded };
}

function readPasswordRule(value: unknown): PasswordRule | null {
  if (!isRecord(value)) {
    return null;
  }
  const { minLength, lowercase, uppercase, number, symbol } = value;
  if (
    typeof minLength !== 'number' ||
    typeof lowercase !== 'boolean' ||
    typeof uppercase !== 'boolean' ||
    typeof number !== 'boolean' ||
    typeof symbol !== 'boolean'
  ) {
    return null;
  }
  return { minLength, lowercase, uppercase, number, symbol };
}

export function readSignInOptions(body: unknown): SignInOptions | null {
  if (!isRecord(body)) {
    return null;
  }
  const { mode } = body;
  const passwordRule = readPasswordRule(body.passwordRule);
  if ((mode !== 'panel' && mode !== 'provider') || passwordRule === null) {
    return null;
  }
  return { mode, passwordRule };
}

export function readSignInResult(body: unknown): SignInResult | null {
  if (!isRecord(body)) {
    return null;
  }
  if (body.status === 'new_password_required') {
    return { status: 'new_password_required' };
  }
  if (body.status === 'signed_in' && typeof body.returnTo === 'string') {
    return { status: 'signed_in', returnTo: body.returnTo };
  }
  return null;
}
