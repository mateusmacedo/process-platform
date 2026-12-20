import { act, renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';

import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';

import { useLinkedRunVersions } from './use-linked-run-version';

const WORKSPACE_ID = 'workspace-1';

function renderLinkedVersions(
  runs: ReturnType<typeof fakeRunApi>,
  links: { migratedFrom: string | null; migratedTo: string | null },
) {
  const wrapper = ({ children }: Readonly<{ children: ReactNode }>) => (
    <PanelApiProvider value={{ runs } as unknown as PanelApi}>
      {children}
    </PanelApiProvider>
  );
  return renderHook(
    () => useLinkedRunVersions({ workspaceId: WORKSPACE_ID, ...links }),
    { wrapper },
  );
}

describe('useLinkedRunVersions', () => {
  it('lê a versão de origem e a de destino das execuções ligadas', async () => {
    const runs = fakeRunApi([
      fakeRun({ runId: 'run-0', processVersion: 2 }),
      fakeRun({ runId: 'run-2', processVersion: 3 }),
    ]);

    const { result } = renderLinkedVersions(runs, {
      migratedFrom: 'run-0',
      migratedTo: 'run-2',
    });

    await waitFor(() => expect(result.current.from).toBe(2));
    expect(result.current.to).toBe(3);
  });

  it('fica sem versão enquanto a leitura da execução ligada não chega', () => {
    const runs = fakeRunApi([fakeRun({ runId: 'run-0', processVersion: 2 })]);

    const { result } = renderLinkedVersions(runs, {
      migratedFrom: 'run-0',
      migratedTo: null,
    });

    expect(result.current.from).toBeNull();
    expect(result.current.to).toBeNull();
  });

  it('fica sem versão quando a execução ligada não pode ser lida', async () => {
    const runs = fakeRunApi([fakeRun({ runId: 'run-0', processVersion: 2 })]);

    const { result } = renderLinkedVersions(runs, {
      migratedFrom: 'run-sumida',
      migratedTo: null,
    });

    await act(async () => {
      await new Promise((resolve) => setTimeout(resolve, 0));
    });
    expect(result.current.from).toBeNull();
  });

  it('não lê nada quando a execução não tem vínculo de migração', async () => {
    const runs = fakeRunApi([fakeRun({ runId: 'run-0', processVersion: 2 })]);

    const { result } = renderLinkedVersions(runs, {
      migratedFrom: null,
      migratedTo: null,
    });

    expect(result.current).toEqual({ from: null, to: null });
  });
});
