import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { succeeded } from '@/shared/api/api-result';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  fakeActivityFailedIncident,
  fakeUncertainEffectIncident,
} from '@/shared/api/run-activity-fake';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import { WorkspaceDirectoryProvider } from '@/shared/process/workspace-directory';

import { IncidentResolutionDialog } from './incident-resolution-dialog';
import { DIRECTORY } from './incident-test-kit';

const REPEAT_ACK = 'Entendo que o efeito pode acontecer duas vezes';

async function renderDialog(incident: IncidentData) {
  const runs = fakeRunApi([fakeRun()]);
  runs.putIncident(incident);
  const onResolved = vi.fn();
  const workspace = vi.fn(() => Promise.resolve(succeeded(DIRECTORY)));
  render(
    <PanelApiProvider value={{ runs } as unknown as PanelApi}>
      <WorkspaceDirectoryProvider
        source={{ workspaceId: 'w-1', reader: { workspace } }}
      >
        <IncidentResolutionDialog
          incident={incident}
          workspaceId="w-1"
          onClose={vi.fn()}
          onResolved={onResolved}
        />
      </WorkspaceDirectoryProvider>
    </PanelApiProvider>,
  );
  const dialog = await screen.findByRole('dialog', {
    name: `Resolver: ${incident.stepName}`,
  });
  return { runs, onResolved, dialog };
}

function choose(dialog: HTMLElement, kind: string): void {
  fireEvent.change(within(dialog).getByLabelText('O que fazer'), {
    target: { value: kind },
  });
}

function confirmButton(dialog: HTMLElement, name: string): HTMLElement {
  return within(dialog).getByRole('button', { name });
}

describe('IncidentResolutionDialog: atividade que falhou', () => {
  it('diz o motivo da falha e oferece repetir, pular e confirmar', async () => {
    const { dialog } = await renderDialog(fakeActivityFailedIncident());

    expect(
      within(dialog).getByText(
        'A atividade automática falhou e não será repetida sozinha. A conexão não tem o segredo configurado.',
      ),
    ).toBeTruthy();
    expect(
      within(dialog)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['Repetir a etapa', 'Pular a etapa', 'Confirmar o resultado']);
    expect(
      within(dialog).getByText(
        'A atividade é chamada de novo, como uma nova tentativa do efeito.',
      ),
    ).toBeTruthy();
  });

  it('repete a atividade sem pedir a confirmação do efeito repetido', async () => {
    const { runs, onResolved, dialog } = await renderDialog(
      fakeActivityFailedIncident(),
    );

    expect(within(dialog).queryByLabelText(REPEAT_ACK)).toBeNull();
    fireEvent.click(confirmButton(dialog, 'Repetir etapa'));

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([{ kind: 'retry' }]);
  });

  it('pula a etapa e segue sem o resultado da atividade', async () => {
    const { runs, onResolved, dialog } = await renderDialog(
      fakeActivityFailedIncident(),
    );

    choose(dialog, 'skip');
    fireEvent.click(confirmButton(dialog, 'Pular etapa'));

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([{ kind: 'skip' }]);
  });
});

describe('IncidentResolutionDialog: efeito incerto', () => {
  it('manda conferir no destino e oferece confirmar o resultado e repetir', async () => {
    const { dialog } = await renderDialog(fakeUncertainEffectIncident());

    expect(
      within(dialog).getByText(
        'Não se sabe se o efeito aconteceu: confira no destino antes de repetir.',
      ),
    ).toBeTruthy();
    expect(
      within(dialog)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['Confirmar o resultado', 'Repetir a etapa']);
  });

  it('confirma o resultado com os valores do formulário do `confirm`', async () => {
    const { runs, onResolved, dialog } = await renderDialog(
      fakeUncertainEffectIncident(),
    );

    fireEvent.click(confirmButton(dialog, 'Confirmar resultado'));
    expect(await within(dialog).findByText('Preencha: Status.')).toBeTruthy();
    expect(runs.resolutions).toHaveLength(0);

    fireEvent.change(within(dialog).getByLabelText('Status'), {
      target: { value: '201' },
    });
    fireEvent.click(confirmButton(dialog, 'Confirmar resultado'));

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([
      { kind: 'confirm', values: { status: 201 } },
    ]);
  });

  it('pede a confirmação explícita para repetir e só habilita o botão depois dela', async () => {
    const { runs, onResolved, dialog } = await renderDialog(
      fakeUncertainEffectIncident(),
    );

    choose(dialog, 'retry');
    expect(
      within(dialog).getByText(/pode repetir o efeito, como enviar a mesma/),
    ).toBeTruthy();
    const button = confirmButton(dialog, 'Repetir etapa') as HTMLButtonElement;
    expect(button.disabled).toBe(true);
    expect(
      (within(dialog).getByLabelText(REPEAT_ACK) as HTMLInputElement).checked,
    ).toBe(false);

    fireEvent.click(within(dialog).getByLabelText(REPEAT_ACK));
    expect(button.disabled).toBe(false);
    fireEvent.click(button);

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([{ kind: 'retry' }]);
  });

  it('desmarca a confirmação ao trocar de resolução', async () => {
    const { dialog } = await renderDialog(fakeUncertainEffectIncident());

    choose(dialog, 'retry');
    fireEvent.click(within(dialog).getByLabelText(REPEAT_ACK));
    choose(dialog, 'confirm');
    expect(within(dialog).queryByLabelText(REPEAT_ACK)).toBeNull();
    choose(dialog, 'retry');

    expect(
      (within(dialog).getByLabelText(REPEAT_ACK) as HTMLInputElement).checked,
    ).toBe(false);
    expect(
      (confirmButton(dialog, 'Repetir etapa') as HTMLButtonElement).disabled,
    ).toBe(true);
  });
});
