import { type ApiResult, failed, succeeded } from './api-result';
import {
  createHttpClient,
  type HttpClientConfig,
  type HttpRequest,
} from './http-client';
import {
  type PasswordResetResult,
  readPasswordResetResult,
  readSignInOptions,
  readSignInResult,
  type SignInOptions,
  type SignInResult,
} from './sign-in-contract';

const SIGN_IN_PATH = '/auth/sign-in';
const NEW_PASSWORD_PATH = '/auth/sign-in/new-password';
const RESET_CODE_PATH = '/auth/password-reset/code';
const RESET_PATH = '/auth/password-reset';

export interface Credentials {
  readonly account: string;
  readonly password: string;
  readonly returnTo: string;
}

export interface NewPassword {
  readonly password: string;
  readonly returnTo: string;
}

export interface PasswordReset {
  readonly account: string;
  readonly code: string;
  readonly password: string;
}

/** As rotas do BFF para entrar e recuperar a senha; a senha e o código só viajam no corpo. */
export interface SignInApi {
  readonly options: () => Promise<ApiResult<SignInOptions>>;
  readonly signIn: (
    credentials: Credentials,
  ) => Promise<ApiResult<SignInResult>>;
  readonly replacePassword: (
    newPassword: NewPassword,
  ) => Promise<ApiResult<SignInResult>>;
  readonly requestResetCode: (account: string) => Promise<ApiResult<null>>;
  readonly resetPassword: (
    reset: PasswordReset,
  ) => Promise<ApiResult<PasswordResetResult>>;
}

interface Reading<T> {
  readonly request: HttpRequest;
  readonly reader: (body: unknown) => T | null;
}

// WHY: caminho a partir da origem do painel, porque as rotas de entrar não têm o prefixo `/panel-api`.
export function createSignInApi(
  config: HttpClientConfig = { baseUrl: '' },
): SignInApi {
  const http = createHttpClient(config);

  async function read<T>({
    request,
    reader,
  }: Reading<T>): Promise<ApiResult<T>> {
    const result = await http.request(request);
    if (!result.ok) {
      return result;
    }
    const value = reader(result.value.body);
    if (value === null) {
      return failed({ kind: 'unexpected', status: result.value.status });
    }
    return succeeded(value);
  }

  async function send(request: HttpRequest): Promise<ApiResult<null>> {
    const result = await http.request(request);
    return result.ok ? succeeded(null) : result;
  }

  return {
    options: () =>
      read({
        request: { method: 'GET', path: SIGN_IN_PATH },
        reader: readSignInOptions,
      }),
    signIn: (credentials) =>
      read({
        request: { method: 'POST', path: SIGN_IN_PATH, body: credentials },
        reader: readSignInResult,
      }),
    replacePassword: (newPassword) =>
      read({
        request: {
          method: 'POST',
          path: NEW_PASSWORD_PATH,
          body: newPassword,
        },
        reader: readSignInResult,
      }),
    requestResetCode: (account) =>
      send({ method: 'POST', path: RESET_CODE_PATH, body: { account } }),
    resetPassword: (reset) =>
      read({
        request: { method: 'POST', path: RESET_PATH, body: reset },
        reader: readPasswordResetResult,
      }),
  };
}
