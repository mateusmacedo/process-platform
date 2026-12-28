// @vitest-environment node
import type { Instrumentation } from 'next';

import { logRequestError, routeOf } from './request-error';
import { captureServerLog } from './server-log-test-kit';

type FailedRequest = Parameters<Instrumentation.onRequestError>[1];
type FailureContext = Parameters<Instrumentation.onRequestError>[2];

const FAKE_TOKEN = 'eyJhbGciOiJub25lIn0.token-falso';

const CONTEXT: FailureContext = {
  routerKind: 'App Router',
  routePath: '/(painel)/quadro/page',
  routeType: 'render',
  renderSource: 'react-server-components',
  revalidateReason: undefined,
};

function requestWith(headers: FailedRequest['headers']): FailedRequest {
  return { path: `/quadro?token=${FAKE_TOKEN}`, method: 'GET', headers };
}

describe('logRequestError', () => {
  it('registra o pedido que falhou, com a rota e o id que ele trouxe', () => {
    const log = captureServerLog();

    logRequestError(
      new RangeError('falhou'),
      requestWith({ 'x-request-id': 'req-1' }),
      CONTEXT,
    );

    expect(log.lines()).toEqual([
      expect.objectContaining({
        level: 'error',
        message: 'Falha ao atender um pedido do painel',
        requestId: 'req-1',
        method: 'GET',
        route: '/quadro',
        kind: 'render',
        errorName: 'RangeError',
      }),
    ]);
  });

  it('não deixa chegar ao log o token que veio na query, no cookie, no cabeçalho ou no texto do erro', () => {
    const log = captureServerLog();

    logRequestError(
      new Error(`token recusado: ${FAKE_TOKEN}`),
      requestWith({
        authorization: `Bearer ${FAKE_TOKEN}`,
        cookie: `bo_access=${FAKE_TOKEN}`,
      }),
      CONTEXT,
    );

    expect(log.lines()).toHaveLength(1);
    expect(log.text()).not.toContain(FAKE_TOKEN);
  });

  it.each([undefined, '', 'com espaço', 'x'.repeat(65), ['a', 'b']])(
    'troca por um id novo o que não serve: %j',
    (received) => {
      const log = captureServerLog();
      const headers =
        received === undefined ? {} : { 'x-request-id': received };

      logRequestError(new Error('falhou'), requestWith(headers), CONTEXT);

      expect(log.lines()[0]).toMatchObject({
        requestId: expect.stringMatching(/^[0-9a-f-]{36}$/),
      });
    },
  );
});

describe('routeOf', () => {
  it.each([
    ['/(painel)/quadro/page', '/quadro'],
    ['/(painel)/processos/[id]/page', '/processos/[id]'],
    ['/(painel)/page', '/'],
    ['/health/route', '/health'],
    ['/quadro', '/quadro'],
  ])('mostra %s como %s', (routePath, route) => {
    expect(routeOf(routePath)).toBe(route);
  });
});
