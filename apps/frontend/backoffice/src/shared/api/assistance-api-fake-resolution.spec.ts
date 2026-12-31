import { createFakeAssistanceApi } from './assistance-api-fake';

describe('createFakeAssistanceApi: desfecho', () => {
  it('recusa com 404 a sugestão que não existe', async () => {
    const api = createFakeAssistanceApi();

    const result = await api.resolveSuggestion({
      workspaceId: 'w-1',
      suggestionId: 's-inexistente',
      body: { resolution: 'applied' },
      idempotencyKey: 'k',
    });

    expect(!result.ok && result.error.status).toBe(404);
  });
});
