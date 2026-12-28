import type { ApiError } from '@/shared/api/api-result';
import {
  passwordChangeMessage,
  passwordMayHaveChanged,
} from '@/shared/api/sign-in-errors';

import type { FormFailure } from './form-error';

/** A falha de uma troca de senha, com o caminho do login quando a senha nova pode já valer. */
export function passwordChangeFailure(
  signInHref: string,
): (error: ApiError) => FormFailure {
  return (error) => ({
    message: passwordChangeMessage(error),
    signInHref: passwordMayHaveChanged(error) ? signInHref : undefined,
  });
}
