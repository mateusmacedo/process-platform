import { render, screen } from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { succeeded } from '@/shared/api/api-result';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';
import { CardProcessScopeProvider } from '../card-process-scope';
import type { BoardCard } from '../model/board';
import { ProcessSection } from './process-section';

describe('ProcessSection: explicar caminho', () => {
  it('oferece a explicação também a quem não vê execuções', async () => {
    const api = {
      explanations: { explain: vi.fn() },
      assistance: {
        readSettings: () =>
          Promise.resolve(succeeded({ enabled: true, revision: 1 })),
      },
    } as unknown as PanelApi;

    render(
      <SessionProvider value={testSession(TEST_WORKSPACE_ID, ['boards:read'])}>
        <PanelApiProvider value={api}>
          <CardProcessScopeProvider boardId="board-1">
            <ProcessSection
              card={{ id: 'c-1' } as BoardCard}
              commands={{
                startRun: vi.fn(),
                delegateTask: vi.fn(),
                rereadCard: vi.fn(),
              }}
              onOpenCard={vi.fn()}
            />
          </CardProcessScopeProvider>
        </PanelApiProvider>
      </SessionProvider>,
    );

    expect(
      await screen.findByRole('button', { name: 'Explicar caminho' }),
    ).toBeTruthy();
  });
});
