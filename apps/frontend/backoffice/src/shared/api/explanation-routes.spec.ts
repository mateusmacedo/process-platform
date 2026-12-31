import { apiRouteOf } from './client-event-routes';

describe('a medida do navegador', () => {
  it('leva a rota da explicação sem o cartão, a execução nem o espaço', () => {
    expect(
      apiRouteOf(
        '/panel-api/v1/workspaces/w-1/assistance/explanations?cardId=c-9&runId=r-1',
      ),
    ).toBe('/panel-api/v1/workspaces/{id}/assistance/explanations');
  });
});
