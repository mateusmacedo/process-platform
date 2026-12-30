import { fireEvent, render, screen, within } from '@testing-library/react';

import {
  ASKS_ONLY_AFTER,
  askingAroundClick,
  askingAroundFilling,
} from '@/core/session/leaving-test-kit';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { fakeTask } from '@/shared/api/task-api-fake';

import { ReassignDialog } from './reassign-dialog';
import { RunControls } from './run-controls';
import { SignalDialog } from './signal-dialog';
import { WorkspaceDirectoryProvider } from './workspace-directory';

describe('pedidos à execução e à tarefa avisam antes de se perder', () => {
  it('dados de um sinal', () => {
    render(
      <SwitchGuardProvider>
        <SignalDialog
          busy={false}
          onCancel={vi.fn()}
          onConfirm={vi.fn()}
          problem=""
          wait={
            {
              activationId: 'a-1',
              step: 'n',
              stepName: 'Aguardar aprovação',
              signalName: 'aprovado',
              eventNames: ['aprovado', 'recusado'],
              exception: null,
            } as unknown as Parameters<typeof SignalDialog>[0]['wait']
          }
        />
      </SwitchGuardProvider>,
    );
    const dialog = screen.getByRole('dialog');
    const field =
      within(dialog).queryByRole('combobox') ??
      within(dialog).getByRole('textbox');

    expect(askingAroundFilling(field, 'recusado')).toEqual(ASKS_ONLY_AFTER);
  });

  it('candidatos escolhidos na reatribuição', async () => {
    render(
      <SwitchGuardProvider>
        <WorkspaceDirectoryProvider
          source={{
            workspaceId: 'w-1',
            reader: {
              workspace: async () => ({
                ok: true as const,
                value: {
                  id: 'w-1',
                  name: 'Jurídico',
                  roles: [{ id: 'r-1', name: 'Comprador', permissions: [] }],
                  groups: [],
                  members: [],
                },
              }),
            } as unknown as Parameters<
              typeof WorkspaceDirectoryProvider
            >[0]['source']['reader'],
          }}
        >
          <ReassignDialog
            busy={false}
            onCancel={vi.fn()}
            onConfirm={vi.fn()}
            problem=""
            refused={[]}
            task={fakeTask({ candidates: [] })}
          />
        </WorkspaceDirectoryProvider>
      </SwitchGuardProvider>,
    );

    expect(
      askingAroundClick(
        await screen.findByRole('checkbox', { name: 'Comprador' }),
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });

  it('motivo do cancelamento de uma execução', async () => {
    const run = fakeRun();
    render(
      <SwitchGuardProvider>
        <PanelApiProvider
          value={{ runs: fakeRunApi([run]) } as unknown as PanelApi}
        >
          <RunControls onChanged={vi.fn()} run={run} workspaceId="w-1" />
        </PanelApiProvider>
      </SwitchGuardProvider>,
    );
    fireEvent.click(screen.getByRole('button', { name: 'Cancelar processo' }));
    const dialog = await screen.findByRole('dialog');

    expect(
      askingAroundFilling(
        within(dialog).getByRole('textbox'),
        'Pedido duplicado',
      ),
    ).toEqual(ASKS_ONLY_AFTER);
  });
});
