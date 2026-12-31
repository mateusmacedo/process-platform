import {
  apiRouteOf,
  screenRouteOf,
  UNKNOWN_SCREEN_ROUTE,
} from './client-event-routes';

describe('apiRouteOf', () => {
  it.each([
    ['/auth/session', '/auth/session'],
    [
      '/panel-api/v1/workspaces/ws-1/boards/b-9/cards?cursor=abc&q=Ana',
      '/panel-api/v1/workspaces/{id}/boards/{id}/cards',
    ],
    [
      '/access/v1/workspaces/financeiro/members/ana@example.com',
      '/access/v1/workspaces/{id}/members/{id}',
    ],
    ['/access/agent-profiles', '/access/agent-profiles'],
    [
      '/access/workspaces/w-1/agents/a-9',
      '/access/workspaces/{id}/agents/{id}',
    ],
    [
      '/access/workspaces/w-1/agent-operators',
      '/access/workspaces/{id}/agent-operators',
    ],
    ['/panel-api/v1/recurso-novo', '/panel-api/v1/{id}'],
  ])('escreve %s como %s', (url, route) => {
    expect(apiRouteOf(url)).toBe(route);
  });
});

describe('screenRouteOf', () => {
  it('mantém a tela conhecida e esconde o endereço de fora da lista', () => {
    const known = ['/', '/quadro'];

    expect(screenRouteOf('/quadro', known)).toBe('/quadro');
    expect(screenRouteOf('/', known)).toBe('/');
    expect(screenRouteOf('/quadro/ana', known)).toBe(UNKNOWN_SCREEN_ROUTE);
  });
});

describe('apiRouteOf na operação assistida', () => {
  it.each([
    [
      '/panel-api/v1/workspaces/w-1/assistance/settings',
      '/panel-api/v1/workspaces/{id}/assistance/settings',
    ],
    [
      '/panel-api/v1/workspaces/w-1/assistance/suggestions/s-1/cancel',
      '/panel-api/v1/workspaces/{id}/assistance/suggestions/{id}/cancel',
    ],
    [
      '/panel-api/v1/workspaces/w-1/assistance/suggestions/s-1/stop',
      '/panel-api/v1/workspaces/{id}/assistance/suggestions/{id}/stop',
    ],
  ])('mantém as palavras de %s', (url, route) => {
    expect(apiRouteOf(url)).toBe(route);
  });
});
