import {
  createHttpClient,
  etagOfRevision,
  type HttpClient,
} from './http-client';

export interface ApiResponseParams {
  readonly status?: number;
  /** Corpo, enviado como JSON; sem ele, a resposta sai sem corpo. */
  readonly body?: unknown;
  /** Revisão que vai no `ETag`; sem ela, a resposta sai sem o cabeçalho. */
  readonly revision?: number;
  readonly contentType?: string;
}

/** Resposta como as da API, para o `fetch` simulado de um teste. */
export function apiResponse(params: ApiResponseParams = {}): Response {
  const { status = 200, body, revision } = params;
  const headers: Record<string, string> = {};
  if (revision !== undefined) {
    headers.ETag = etagOfRevision(revision);
  }
  if (body === undefined) {
    return new Response(null, { status, headers });
  }
  headers['Content-Type'] = params.contentType ?? 'application/json';
  return new Response(JSON.stringify(body), { status, headers });
}

/** Uma chamada que o `fetch` simulado recebeu, já no formato em que o teste confere. */
export interface SentRequest {
  readonly url: string;
  readonly method: string | undefined;
  readonly headers: Readonly<Record<string, string>>;
  /** Corpo lido de volta do JSON enviado; `undefined` quando a chamada foi sem corpo. */
  readonly body: unknown;
}

/** O endereço da chamada, nas três formas que o `fetch` aceita. */
function urlOf(input: RequestInfo | URL): string {
  if (typeof input === 'string') {
    return input;
  }
  if (input instanceof URL) {
    return input.href;
  }
  return input.url;
}

/** Lê os argumentos de uma chamada ao `fetch` simulado, como `fetchMock.mock.calls[0]`. */
export function sentRequest(call: Parameters<typeof fetch>): SentRequest {
  const [input, init] = call;
  const text = init?.body;
  return {
    url: urlOf(input),
    method: init?.method,
    headers: Object.fromEntries(new Headers(init?.headers).entries()),
    body: typeof text === 'string' ? JSON.parse(text) : undefined,
  };
}

/** O `fetch` simulado, para conferir as chamadas que o cliente fez. */
export type FetchMock = ReturnType<typeof vi.fn<typeof fetch>>;

/** O cliente HTTP da API do painel sobre um `fetch` simulado que responde sempre com `answer()`. */
export interface AnsweringClient {
  readonly client: HttpClient;
  readonly fetchMock: FetchMock;
  /** A última chamada que o cliente fez, já no formato em que o teste confere. */
  readonly lastSent: () => SentRequest;
}

export function clientAnswering(answer: () => Response): AnsweringClient {
  const fetchMock = vi.fn<typeof fetch>(async () => answer());
  const client = createHttpClient({ baseUrl: '/panel-api', fetch: fetchMock });
  return {
    client,
    fetchMock,
    lastSent: () =>
      sentRequest(fetchMock.mock.calls.at(-1) as Parameters<typeof fetch>),
  };
}

/** O texto de um arquivo baixado; o `Blob` do jsdom não tem `text()`. */
export function blobText(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => reject(reader.error);
    reader.readAsText(blob);
  });
}
