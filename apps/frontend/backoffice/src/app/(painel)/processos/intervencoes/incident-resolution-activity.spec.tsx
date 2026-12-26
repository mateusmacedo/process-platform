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
import { fakeIncident } from '@/shared/api/run-incident-fake';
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

describe('IncidentResolutionDialog: erros', () => {
  it('registra a falha do efeito incerto', async () => {
    const incident = fakeUncertainEffectIncident({
      allowedResolutions: ['confirm', 'retry', 'fail'],
    });
    const { runs, onResolved, dialog } = await renderDialog(incident);

    choose(dialog, 'fail');
    fireEvent.click(confirmButton(dialog, 'Registrar falha'));

    await waitFor(() => expect(onResolved).toHaveBeenCalled());
    expect(runs.resolutions).toEqual([
      expect.objectContaining({ kind: 'fail' }),
    ]);
  });

  it('encerra o caminho do erro sem captura sem pedir valores', async () => {
    const incident = fakeIncident({
      cause: 'unhandled-error',
      stepName: 'Falhou',
      allowedResolutions: ['confirm'],
      detail: { code: 'REC', message: 'O erro "Recusado" não foi capturado.' },
    });
    const { runs, onResolved, dialog } = await renderDialog(incident);

    expect(
      within(dialog).getByText(
        'O erro "Recusado" não foi capturado. Código: REC.',
      ),
    ).toBeTruthy();
    choose(dialog, 'confirm');
    fireEvent.click(confirmButton(dialog, 'Encerrar caminho'));

    await waitFor(() => expect(onResolved).toHaveBeenCalled());
    expect(runs.resolutions).toHaveLength(1);
  });

  it('deixa seguir o ciclo que passou do máximo de voltas', async () => {
    const incident = fakeIncident({
      cause: 'cycle-limit',
      stepName: 'Voltar',
      allowedResolutions: ['retry'],
      detail: {
        message: 'O ciclo passou 100 vezes por "Voltar" sem seguir adiante.',
      },
    });
    const { runs, onResolved, dialog } = await renderDialog(incident);

    expect(within(dialog).getByText(/passou 100 vezes/)).toBeTruthy();
    choose(dialog, 'retry');
    fireEvent.click(confirmButton(dialog, 'Continuar ciclo'));

    await waitFor(() => expect(onResolved).toHaveBeenCalled());
    expect(runs.resolutions).toEqual([
      expect.objectContaining({ kind: 'retry' }),
    ]);
  });
});

describe('IncidentResolutionDialog: repetição do evento de borda', () => {
  it('tenta de novo a repetição que parou perto do limite do histórico', async () => {
    const incident = fakeIncident({
      cause: 'history-limit',
      stepName: 'Analisar pedido',
      allowedResolutions: ['retry'],
    });
    const { runs, onResolved, dialog } = await renderDialog(incident);

    expect(
      within(dialog).getByText(/o histórico desta execução está perto/),
    ).toBeTruthy();
    expect(
      within(dialog)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['Tentar repetir de novo']);
    fireEvent.click(confirmButton(dialog, 'Tentar repetir de novo'));

    await waitFor(() => expect(onResolved).toHaveBeenCalled());
    expect(runs.resolutions).toEqual([
      expect.objectContaining({ kind: 'retry' }),
    ]);
  });

  it('segue sem o evento de borda que não pôde ser calculado, sem pedir observação', async () => {
    const incident = fakeIncident({
      cause: 'timer-not-evaluated',
      stepName: 'Analisar pedido',
      allowedResolutions: ['skip'],
    });
    const { runs, onResolved, dialog } = await renderDialog(incident);

    expect(within(dialog).queryByLabelText('Observação')).toBeNull();
    fireEvent.click(confirmButton(dialog, 'Seguir sem o evento de borda'));

    await waitFor(() => expect(onResolved).toHaveBeenCalled());
    expect(runs.resolutions).toEqual([
      expect.objectContaining({ kind: 'skip' }),
    ]);
  });
});
