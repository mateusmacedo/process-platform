import { type SentRequest, sentRequest } from '@/shared/api/api-test-kit';
import { createHttpClient } from '@/shared/api/http-client';
import { createSignInApi, type SignInApi } from '@/shared/api/sign-in-api';

export const RULE = {
  minLength: 8,
  lowercase: true,
  uppercase: true,
  number: true,
  symbol: true,
} as const;

/** Uma senha que cumpre a regra, nova a cada rodada. */
export const GOOD_PASSWORD = `Aa1-${crypto.randomUUID()}`;

export const PANEL_OPTIONS = { mode: 'panel', passwordRule: RULE } as const;

export interface FakeAnswer {
  readonly status: number;
  readonly body?: unknown;
}

export interface FakeBff {
  readonly api: SignInApi;
  readonly sent: SentRequest[];
}

export interface FakeRefusal {
  readonly status: number;
  readonly code: string;
  readonly message?: string;
}

export function refusal({ status, code, message = 'Recusado.' }: FakeRefusal) {
  return { status, body: { error: { code, message, requestId: 'req-1' } } };
}

/**
 * O BFF falso das rotas de entrar, por cima do cliente real: cada chave é `MÉTODO caminho`, e as respostas de uma rota
 * saem na ordem, repetindo a última.
 */
export function fakeBff(
  routes: Readonly<Record<string, readonly FakeAnswer[]>>,
): FakeBff {
  const sent: SentRequest[] = [];
  const answered = new Map<string, number>();
  const send: typeof fetch = async (...call) => {
    const request = sentRequest(call);
    sent.push(request);
    const key = `${request.method ?? 'GET'} ${request.url}`;
    const answers =
      routes[key] ??
      (key === 'GET /auth/sign-in'
        ? [{ status: 200, body: PANEL_OPTIONS }]
        : undefined);
    if (answers === undefined) {
      throw new Error(`rota sem resposta: ${key}`);
    }
    const index = answered.get(key) ?? 0;
    answered.set(key, index + 1);
    const answer = answers[Math.min(index, answers.length - 1)];
    const text = answer.body === undefined ? null : JSON.stringify(answer.body);
    return new Response(text, { status: answer.status });
  };
  const client = createHttpClient({ baseUrl: '', fetch: send });
  return { api: createSignInApi(client), sent };
}
