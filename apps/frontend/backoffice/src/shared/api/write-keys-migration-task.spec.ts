import { apiResponse, clientAnswering } from './api-test-kit';
import { createMigrationApi } from './migration-api';
import { createTaskApi } from './task-api';

const ON = { workspaceId: 'w-1', idempotencyKey: 'key-1' };

describe('chave das gravações de migração e conferência', () => {
  it.each([
    [
      'criar o plano',
      (client: Parameters<typeof createMigrationApi>[0]) =>
        createMigrationApi(client).createPlan({ ...ON, processId: 'p-1' }),
    ],
    [
      'trocar o mapa',
      (client: Parameters<typeof createMigrationApi>[0]) =>
        createMigrationApi(client).replaceNodeMap({
          ...ON,
          planId: 'plan-1',
          nodeMap: {},
          revision: 1,
        }),
    ],
    [
      'cancelar o lote',
      (client: Parameters<typeof createMigrationApi>[0]) =>
        createMigrationApi(client).cancelBatch({ ...ON, batchId: 'b-1' }),
    ],
    [
      'conferir o campo',
      (client: Parameters<typeof createTaskApi>[0]) =>
        createTaskApi(client).checkField({
          ...ON,
          taskId: 't-1',
          fieldId: 'f-1',
          value: 'x',
        }),
    ],
  ])('manda a Idempotency-Key ao %s', async (_name, send) => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: {} }),
    );

    await send(client);

    expect(lastSent().headers).toMatchObject({ 'idempotency-key': 'key-1' });
  });
});
