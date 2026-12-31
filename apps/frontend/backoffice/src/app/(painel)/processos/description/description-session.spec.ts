import { failed, succeeded } from '@/shared/api/api-result';
import type { ProcessApi } from '@/shared/api/process-api';

import { createDescriptionSession } from './description-session';

function sessionOf(api: Partial<ProcessApi>) {
  return createDescriptionSession({
    api: api as ProcessApi,
    workspaceId: 'w-1',
    processId: 'proc-1',
    revisionNumber: () => 1,
    onClose: () => undefined,
  });
}

const DOCUMENT = {
  version: 2,
  lanes: [],
  graph: { nodes: [], edges: [] },
} as const;

describe('createDescriptionSession', () => {
  it('não devolve rascunho quando a leitura falha', async () => {
    const session = sessionOf({
      readDraft: async () => failed({ kind: 'network' }),
    });

    await expect(session.readServerDraft()).resolves.toBeNull();
  });

  it('não devolve contagens quando a validação falha', async () => {
    const session = sessionOf({
      validateDocument: async () => failed({ kind: 'server' }),
    });

    await expect(session.validate(DOCUMENT)).resolves.toBeNull();
  });

  it('separa os erros dos avisos da validação', async () => {
    const issues = [
      { severity: 'error' },
      { severity: 'warning' },
      { severity: 'warning' },
    ];
    const session = sessionOf({
      validateDocument: (async () =>
        succeeded({ issues })) as unknown as ProcessApi['validateDocument'],
    });

    await expect(session.validate(DOCUMENT)).resolves.toEqual({
      errors: 1,
      warnings: 2,
    });
  });
});
