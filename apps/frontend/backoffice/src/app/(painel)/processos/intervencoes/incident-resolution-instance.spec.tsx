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
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import { fakeIncident } from '@/shared/api/run-incident-fake';
import { WorkspaceDirectoryProvider } from '@/shared/process/workspace-directory';

import { IncidentResolutionDialog } from './incident-resolution-dialog';
import {
  DIRECTORY,
  renderIncidents,
  runsWithIncidents,
} from './incident-test-kit';

const APPROVAL_CHOICES = [
  { id: 'approved', name: 'Aprovado' },
  { id: 'rejected', name: 'Rejeitado' },
];

function expiredInstance(changes: Partial<IncidentData> = {}): IncidentData {
  return fakeIncident({
    stepName: 'Aprovar compra',
    choices: APPROVAL_CHOICES,
    repetition: { mode: 'parallel', number: 2, total: 3, item: 'Papel' },
    ...changes,
  });
}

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

function press(dialog: HTMLElement, name: string): void {
  fireEvent.click(within(dialog).getByRole('button', { name }));
}

describe('IncidentResolutionDialog: instância da etapa que se repete', () => {
  it('diz qual instância parou', async () => {
    const { dialog } = await renderDialog(expiredInstance());

    expect(within(dialog).getByText('Instância 2 de 3: Papel')).toBeTruthy();
  });

  it('pula a instância sem pedir o caminho', async () => {
    const { runs, onResolved, dialog } = await renderDialog(expiredInstance());

    choose(dialog, 'skip');
    expect(within(dialog).queryByLabelText('Caminho')).toBeNull();
    expect(
      within(dialog).getByText(/a posição dela fica vazia nas listas da etapa/),
    ).toBeTruthy();
    press(dialog, 'Pular etapa');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([{ kind: 'skip' }]);
    expect(runs.resolutions[0]?.exit).toBeUndefined();
  });

  it('esquece o caminho escolhido no confirmar quando a pessoa troca para pular', async () => {
    const { runs, onResolved, dialog } = await renderDialog(expiredInstance());

    choose(dialog, 'confirm');
    fireEvent.change(within(dialog).getByLabelText('Caminho'), {
      target: { value: 'approved' },
    });
    choose(dialog, 'skip');
    press(dialog, 'Pular etapa');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions[0]?.exit).toBeUndefined();
  });

  it('pede a decisão para confirmar a instância da aprovação', async () => {
    const { runs, onResolved, dialog } = await renderDialog(expiredInstance());

    choose(dialog, 'confirm');
    press(dialog, 'Confirmar resultado');
    expect(
      await within(dialog).findByText(
        'Escolha o caminho por onde o processo segue.',
      ),
    ).toBeTruthy();

    fireEvent.change(within(dialog).getByLabelText('Caminho'), {
      target: { value: 'approved' },
    });
    press(dialog, 'Confirmar resultado');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([
      { kind: 'confirm', exit: 'approved' },
    ]);
  });
});

describe('IncidentResolutionDialog: origem da repetição', () => {
  it('diz por que a etapa parou e manda calcular de novo', async () => {
    const { runs, onResolved, dialog } = await renderDialog(
      fakeIncident({
        cause: 'repetition-input',
        stepName: 'Cotar',
        allowedResolutions: ['retry'],
        detail: {
          code: 'repetition_input_error',
          message: 'A expressão precisa resultar em uma lista.',
        },
      }),
    );

    expect(
      within(dialog).getByText(
        'O processo não conseguiu calcular quantas instâncias a etapa abre. A expressão precisa resultar em uma lista.',
      ),
    ).toBeTruthy();
    expect(
      within(dialog).getByText(/calcula de novo quantas instâncias abrir/),
    ).toBeTruthy();
    press(dialog, 'Repetir etapa');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([{ kind: 'retry' }]);
  });
});

describe('IncidentList: instância da etapa que se repete', () => {
  it('diz na linha qual instância parou', async () => {
    renderIncidents({ runs: runsWithIncidents([expiredInstance()]) });

    const table = await screen.findByRole('table', {
      name: 'Intervenções abertas',
    });

    expect(within(table).getByText('Instância 2 de 3: Papel')).toBeTruthy();
  });
});
