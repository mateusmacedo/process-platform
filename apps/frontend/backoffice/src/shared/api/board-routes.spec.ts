import { apiResponse, clientAnswering } from './api-test-kit';
import {
  boardPath,
  call,
  callRevision,
  cardPath,
  commandHeaders,
  nothing,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';

describe('caminhos do serviço board', () => {
  it('monta o caminho do workspace, do quadro e do cartão', () => {
    expect(workspacePath({ workspaceId: 'w-1' })).toBe('/v1/workspaces/w-1');
    expect(boardPath({ workspaceId: 'w-1', boardId: 'b-1' })).toBe(
      '/v1/workspaces/w-1/boards/b-1',
    );
    expect(cardPath({ workspaceId: 'w-1', cardId: 'k-1' })).toBe(
      '/v1/workspaces/w-1/cards/k-1',
    );
  });

  it('codifica o id que tem caractere reservado', () => {
    expect(segment('a/b c')).toBe('a%2Fb%20c');
    expect(cardPath({ workspaceId: 'w 1', cardId: 'k/1' })).toBe(
      '/v1/workspaces/w%201/cards/k%2F1',
    );
  });

  it('põe a busca no caminho só quando ela tem parâmetros', () => {
    const query = new URLSearchParams({ cursor: 'abc' });

    expect(withQuery({ path: '/boards', query })).toBe('/boards?cursor=abc');
    expect(withQuery({ path: '/boards', query: new URLSearchParams() })).toBe(
      '/boards',
    );
  });
});

describe('commandHeaders', () => {
  it('leva a chave da intenção e a revisão do If-Match', () => {
    expect(commandHeaders({ idempotencyKey: 'key-1', revision: 3 })).toEqual({
      idempotencyKey: 'key-1',
      ifMatch: 3,
    });
    expect(commandHeaders({ idempotencyKey: 'key-1' })).toEqual({
      idempotencyKey: 'key-1',
      ifMatch: undefined,
    });
  });
});

describe('call', () => {
  const request = { method: 'GET', path: '/boards' } as const;

  it('lê o corpo da resposta com o leitor', async () => {
    const { client } = clientAnswering(() => apiResponse({ body: { n: 2 } }));

    const result = await call({
      client,
      request,
      read: (body) => (body as { n: number }).n,
    });

    expect(result).toEqual({ ok: true, value: 2 });
  });

  it('devolve unexpected com o status quando o corpo está fora do contrato', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({ status: 201, body: {} }),
    );

    const result = await call({ client, request, read: () => null });

    expect(result).toMatchObject({
      ok: false,
      error: { kind: 'unexpected', status: 201 },
    });
  });

  it('repassa a falha do cliente sem ler o corpo', async () => {
    const { client } = clientAnswering(() => apiResponse({ status: 404 }));
    const read = vi.fn(nothing);

    const result = await call({ client, request, read });

    expect(result).toMatchObject({ ok: false, error: { kind: 'not-found' } });
    expect(read).not.toHaveBeenCalled();
  });

  it('aceita a resposta sem corpo quando o leitor não espera um', async () => {
    const { client } = clientAnswering(() => apiResponse({ status: 204 }));

    const result = await call({ client, request, read: nothing });

    expect(result).toEqual({ ok: true, value: undefined });
  });
});

describe('callRevision', () => {
  const request = { method: 'DELETE', path: '/labels/l-1' } as const;

  it('devolve a revisão nova que a resposta sem corpo traz no ETag', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({ status: 204, revision: 8 }),
    );

    const result = await callRevision({ client, request });

    expect(result).toEqual({ ok: true, value: 8 });
  });

  it('devolve nulo quando a resposta não traz o ETag', async () => {
    const { client } = clientAnswering(() => apiResponse({ status: 204 }));

    const result = await callRevision({ client, request });

    expect(result).toEqual({ ok: true, value: null });
  });

  it('devolve a falha do cliente', async () => {
    const { client } = clientAnswering(() => apiResponse({ status: 412 }));

    const result = await callRevision({ client, request });

    expect(result).toMatchObject({
      ok: false,
      error: { kind: 'conflict', status: 412 },
    });
  });
});
