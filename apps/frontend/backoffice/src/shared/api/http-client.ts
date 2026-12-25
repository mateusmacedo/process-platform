import { type ApiResult, failed, kindOfStatus, succeeded } from './api-result';
import { reportRequestFailure } from './client-events';
import { parseProblem } from './problem';
import { requestIdOf } from './support-code';

export type HttpMethod = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE';

export interface HttpRequest {
  readonly method: HttpMethod;
  /** Caminho a partir do endereço base, começando com `/`. */
  readonly path: string;
  /** Corpo, enviado como JSON. */
  readonly body?: unknown;
  /** Revisão lida do documento, enviada em `If-Match`: o número da revisão ou, quando o `ETag` é um id, o id. */
  readonly ifMatch?: number | string;
  /** Chave da intenção, enviada em `Idempotency-Key`; a mesma em cada nova tentativa da mesma ação. */
  readonly idempotencyKey?: string;
}

export interface HttpResponse {
  readonly status: number;
  /** Corpo lido como JSON; `undefined` quando a resposta veio sem corpo. */
  readonly body: unknown;
  /** Revisão lida do `ETag`; `null` sem o cabeçalho ou com ele fora do formato `"<inteiro>"`. */
  readonly revision: number | null;
}

/** O arquivo baixado: o corpo binário e o nome que o servidor deu a ele. */
export interface FileDownload {
  readonly blob: Blob;
  /** Nome do `Content-Disposition`; `null` sem o cabeçalho ou sem o nome nele. */
  readonly fileName: string | null;
}

export interface HttpClient {
  /** Faz a chamada e devolve a resposta de sucesso ou o erro tipado; não rejeita por falha de rede nem de servidor. */
  readonly request: (request: HttpRequest) => Promise<ApiResult<HttpResponse>>;
  /** Baixa o arquivo do caminho (`GET`), sem ler o corpo como JSON; a falha chega como o erro tipado de `request`. */
  readonly download: (path: string) => Promise<ApiResult<FileDownload>>;
}

export interface HttpClientConfig {
  /** Endereço base da API, sem barra no fim. */
  readonly baseUrl: string;
  /** Tempo limite de cada chamada, em milissegundos. */
  readonly timeoutMs?: number;
  /** O `fetch` a usar no lugar do global. */
  readonly fetch?: typeof fetch;
}

export const DEFAULT_TIMEOUT_MS = 10_000;

const REQUEST_ID_HEADER = 'X-Request-Id';

const ETAG_REVISION = /^(?:W\/)?"(\d+)"$/;

/**
 * WHY: a rota do arquivo só produz `application/octet-stream`; pedir só JSON faria o servidor recusar a leitura, e o
 * corpo de erro continua chegando em JSON.
 */
const DOWNLOAD_ACCEPT =
  'application/octet-stream, application/problem+json;q=0.9, application/json;q=0.8';

const UTF8_FILE_NAME = /filename\*\s*=\s*UTF-8''([^;]+)/i;
const PLAIN_FILE_NAME = /filename\s*=\s*(?:"([^"]*)"|([^;]+))/i;

// WHY: o nome codificado fora do RFC 8187 não tem como ser lido; o nome em ASCII, quando vier, fica no lugar dele.
function decodedFileName(encoded: string): string | null {
  try {
    return decodeURIComponent(encoded.trim());
  } catch {
    return null;
  }
}

/** O nome do arquivo de um `Content-Disposition`: o `filename*` em UTF-8 (RFC 8187) antes do `filename` em ASCII. */
export function fileNameOf(disposition: string | null): string | null {
  if (disposition === null) {
    return null;
  }
  const encoded = UTF8_FILE_NAME.exec(disposition)?.[1];
  const decoded = encoded === undefined ? null : decodedFileName(encoded);
  if (decoded !== null && decoded !== '') {
    return decoded;
  }
  const plain = PLAIN_FILE_NAME.exec(disposition);
  const name = (plain?.[1] ?? plain?.[2] ?? '').trim();
  return name === '' ? null : name;
}

/** A revisão que um `ETag` no formato `"<inteiro>"` carrega; `null` para qualquer outro valor. */
export function revisionOfEtag(etag: string | null): number | null {
  if (etag === null) {
    return null;
  }
  const digits = ETAG_REVISION.exec(etag.trim())?.[1];
  if (digits === undefined) {
    return null;
  }
  const revision = Number(digits);
  return Number.isSafeInteger(revision) && revision > 0 ? revision : null;
}

/** O valor de `ETag` e de `If-Match` de uma revisão, numerada ou identificada por um id. */
export function etagOfRevision(revision: number | string): string {
  return `"${revision}"`;
}

function toHeaders(request: HttpRequest): Record<string, string> {
  const headers: Record<string, string> = {
    Accept: 'application/json, application/problem+json',
  };
  if (request.body !== undefined) {
    headers['Content-Type'] = 'application/json';
  }
  if (request.ifMatch !== undefined) {
    headers['If-Match'] = etagOfRevision(request.ifMatch);
  }
  if (request.idempotencyKey !== undefined) {
    headers['Idempotency-Key'] = request.idempotencyKey;
  }
  return headers;
}

interface InitParams {
  readonly request: HttpRequest;
  readonly signal: AbortSignal;
}

// WHY: o documento muda no servidor sem o endereço mudar; uma resposta guardada pelo navegador faria a releitura
// devolver a revisão antiga.
function toInit(params: InitParams): RequestInit {
  const { request, signal } = params;
  const hasBody = request.body !== undefined;
  return {
    method: request.method,
    headers: toHeaders(request),
    body: hasBody ? JSON.stringify(request.body) : undefined,
    signal,
    cache: 'no-store',
  };
}

interface ReadBody {
  /** O corpo estava vazio ou era JSON válido. */
  readonly readable: boolean;
  readonly value: unknown;
}

// WHY: corpo que não é JSON (página de erro de um proxy, por exemplo) não tem o que ser lido; quem decide o que isso
// significa é o status da resposta.
async function readBody(response: Response): Promise<ReadBody> {
  const text = await response.text();
  if (text.trim() === '') {
    return { readable: true, value: undefined };
  }
  try {
    return { readable: true, value: JSON.parse(text) };
  } catch {
    return { readable: false, value: undefined };
  }
}

interface ResultParams {
  readonly response: Response;
  readonly body: ReadBody;
}

function failedResponse(params: ResultParams): ApiResult<never> {
  const { response, body } = params;
  const { status } = response;
  const problem = parseProblem({ body: body.value, status });
  return failed({
    kind: kindOfStatus(status),
    status,
    problem: problem ?? undefined,
    requestId: requestIdOf(response.headers.get(REQUEST_ID_HEADER)),
  });
}

function toResult(params: ResultParams): ApiResult<HttpResponse> {
  const { response, body } = params;
  const { status } = response;
  if (!response.ok) {
    return failedResponse(params);
  }
  if (!body.readable) {
    return failed({
      kind: 'unexpected',
      status,
      requestId: requestIdOf(response.headers.get(REQUEST_ID_HEADER)),
    });
  }
  return succeeded({
    status,
    body: body.value,
    revision: revisionOfEtag(response.headers.get('ETag')),
  });
}

interface ExchangeParams<T> {
  readonly method: HttpMethod;
  readonly path: string;
  readonly init: (signal: AbortSignal) => RequestInit;
  readonly read: (response: Response) => Promise<ApiResult<T>>;
}

async function toDownload(
  response: Response,
): Promise<ApiResult<FileDownload>> {
  if (!response.ok) {
    const body = await readBody(response);
    return failedResponse({ response, body });
  }
  const blob = await response.blob();
  const fileName = fileNameOf(response.headers.get('Content-Disposition'));
  return succeeded({ blob, fileName });
}

// WHY: o `fetch` rejeita sem dizer o motivo (rede, DNS, CORS) e também quando é abortado; o que separa os
// dois casos é o tempo limite deste cliente ter disparado. O erro em si não tem o que dizer ao usuário.
function rejectionReason(signal: AbortSignal): 'timeout' | 'network' {
  return signal.aborted ? 'timeout' : 'network';
}

/**
 * Cliente HTTP da API do painel sobre o `fetch`: JSON na ida e na volta, tempo limite por chamada, a revisão do
 * documento lida do `ETag` e enviada em `If-Match`, o arquivo baixado com o nome dele, e toda falha devolvida como erro
 * tipado. A que nem teve resposta entra também no relato ao BFF (`client-events`), que é quem a veria.
 *
 * NOTE: o `fetch` global é lido a cada chamada, e não aqui, para valer o que estiver no lugar dele na hora.
 */
export function createHttpClient(config: HttpClientConfig): HttpClient {
  const { baseUrl, timeoutMs = DEFAULT_TIMEOUT_MS } = config;
  const send: typeof fetch =
    config.fetch ?? ((input, init) => globalThis.fetch(input, init));

  async function exchange<T>(params: ExchangeParams<T>): Promise<ApiResult<T>> {
    const { method, path, init, read } = params;
    const url = `${baseUrl}${path}`;
    const startedAt = performance.now();
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const response = await send(url, init(controller.signal));
      return await read(response);
    } catch {
      const reason = rejectionReason(controller.signal);
      const durationMs = Math.round(performance.now() - startedAt);
      reportRequestFailure({ method, url, reason, durationMs });
      return failed({ kind: reason });
    } finally {
      clearTimeout(timer);
    }
  }

  return {
    request: (request) =>
      exchange({
        method: request.method,
        path: request.path,
        init: (signal) => toInit({ request, signal }),
        read: async (response) => {
          const body = await readBody(response);
          return toResult({ response, body });
        },
      }),
    download: (path) =>
      exchange({
        method: 'GET',
        path,
        init: (signal) => ({
          method: 'GET',
          headers: { Accept: DOWNLOAD_ACCEPT },
          signal,
          cache: 'no-store',
        }),
        read: toDownload,
      }),
  };
}
