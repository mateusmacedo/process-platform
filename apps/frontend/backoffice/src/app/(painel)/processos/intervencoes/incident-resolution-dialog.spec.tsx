import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { failed, succeeded } from '@/shared/api/api-result';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeRunApi,
  fakeRun,
  fakeRunApi,
} from '@/shared/api/run-api-fake';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import { fakeIncident } from '@/shared/api/run-incident-fake';
import {
  CONDITIONAL_FIELDS,
  rulesLoad,
} from '@/shared/process/form-rule-test-kit';
import { WorkspaceDirectoryProvider } from '@/shared/process/workspace-directory';

import { IncidentResolutionDialog } from './incident-resolution-dialog';
import { DIRECTORY } from './incident-test-kit';

vi.mock('@/shared/process/cel-form-rules', async (importOriginal) => {
  const kit = await import('@/shared/process/form-rule-test-kit');
  return kit.stallableCelRules(await importOriginal());
});

const WITH_CHOICES = fakeIncident({
  stepName: 'Aprovar contrato',
  choices: [
    { id: 'x-1', name: 'Aprovado' },
    { id: 'x-2', name: 'Rejeitado' },
  ],
  fields: [
    { id: 'f-1', label: 'Parecer', type: 'text', required: true },
    { id: 'f-2', label: 'Urgente', type: 'checkbox', required: false },
  ],
});

interface Rendered {
  readonly runs: FakeRunApi;
  readonly onResolved: ReturnType<typeof vi.fn>;
  readonly dialog: HTMLElement;
}

async function renderDialog(
  incident: IncidentData,
  run = fakeRun(),
): Promise<Rendered> {
  const runs = fakeRunApi([run]);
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

/** As chaves de intenção que o serviço recebeu; o primeiro pedido falha na rede, e os seguintes seguem o falso. */
function keysSentTo(runs: FakeRunApi): string[] {
  const sent: string[] = [];
  const resolve = runs.resolveIncident;
  vi.spyOn(runs, 'resolveIncident').mockImplementation(async (received) => {
    sent.push(received.idempotencyKey);
    return sent.length === 1 ? failed({ kind: 'network' }) : resolve(received);
  });
  return sent;
}

function choose(dialog: HTMLElement, kind: string): void {
  fireEvent.change(within(dialog).getByLabelText('O que fazer'), {
    target: { value: kind },
  });
}

function confirm(dialog: HTMLElement, name: string): void {
  fireEvent.click(within(dialog).getByRole('button', { name }));
}

describe('IncidentResolutionDialog', () => {
  it('diz que a confirmação confere o valor na API ao confirmar', async () => {
    const { dialog } = await renderDialog(
      fakeIncident({
        allowedResolutions: ['confirm'],
        fields: [
          {
            id: 'f-1',
            label: 'CNPJ',
            type: 'text',
            required: false,
            check: {
              connectionId: 'conn-1',
              path: '/cnpj/{valor}',
              message: 'CNPJ não encontrado.',
              whenUnavailable: 'block',
            },
          },
        ],
      }),
    );

    expect(
      await within(dialog).findByText(
        'O valor é conferido na API ao confirmar.',
      ),
    ).toBeTruthy();
  });

  it('oferece só as resoluções que o serviço permite e começa pela primeira', async () => {
    const { dialog } = await renderDialog(
      fakeIncident({ allowedResolutions: ['skip', 'reassign'] }),
    );

    const options = within(dialog)
      .getAllByRole('option')
      .map((option) => option.textContent);
    expect(options).toEqual(['Pular a etapa', 'Reatribuir a tarefa']);
    expect(
      (within(dialog).getByLabelText('O que fazer') as HTMLSelectElement).value,
    ).toBe('skip');
  });

  it('diz a causa e o que a repetição faz nessa causa', async () => {
    const { dialog } = await renderDialog(
      fakeIncident({ cause: 'capacity-expired' }),
    );

    expect(
      within(dialog).getByText(
        'O prazo da espera por vaga venceu e a coluna do marco continuou cheia.',
      ),
    ).toBeTruthy();
    expect(
      within(dialog).getByText(
        'O processo pede o marco ao quadro de novo, e a espera volta ao fim da fila, com prazo novo.',
      ),
    ).toBeTruthy();
  });

  it('repete a etapa sem a observação, que a repetição não guarda, e entrega o recibo', async () => {
    const { runs, onResolved, dialog } = await renderDialog(WITH_CHOICES);

    expect(within(dialog).queryByLabelText('Observação')).toBeNull();
    confirm(dialog, 'Repetir etapa');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([
      { incidentId: 'inc-1', kind: 'retry' },
    ]);
    expect(runs.resolutions[0]?.note).toBeUndefined();
    expect(runs.resolutions[0]?.exit).toBeUndefined();
  });

  it('pula com a observação aparada, que a etapa guarda', async () => {
    const { runs, onResolved, dialog } = await renderDialog(fakeIncident());

    choose(dialog, 'skip');
    fireEvent.change(within(dialog).getByLabelText('Observação'), {
      target: { value: '  tentar de novo  ' },
    });
    confirm(dialog, 'Pular etapa');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([
      { kind: 'skip', note: 'tentar de novo' },
    ]);
  });

  it('pula pelo caminho escolhido, e antes de escolher pede o caminho', async () => {
    const { runs, onResolved, dialog } = await renderDialog(WITH_CHOICES);

    choose(dialog, 'skip');
    confirm(dialog, 'Pular etapa');
    expect(
      await within(dialog).findByText(
        'Escolha o caminho por onde o processo segue.',
      ),
    ).toBeTruthy();
    expect(runs.resolutions).toHaveLength(0);

    fireEvent.change(within(dialog).getByLabelText('Caminho'), {
      target: { value: 'x-2' },
    });
    confirm(dialog, 'Pular etapa');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([{ kind: 'skip', exit: 'x-2' }]);
  });

  it('pula sem escolher o caminho quando a etapa não tem escolhas', async () => {
    const { runs, onResolved, dialog } = await renderDialog(fakeIncident());

    choose(dialog, 'skip');
    expect(within(dialog).queryByLabelText('Caminho')).toBeNull();
    confirm(dialog, 'Pular etapa');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions[0]?.exit).toBeUndefined();
  });

  it('confirma o resultado com os valores dos campos e antes pede o que falta', async () => {
    const { runs, onResolved, dialog } = await renderDialog(WITH_CHOICES);

    choose(dialog, 'confirm');
    confirm(dialog, 'Confirmar resultado');
    expect(await within(dialog).findByText('Preencha: Parecer.')).toBeTruthy();

    fireEvent.change(within(dialog).getByLabelText('Parecer'), {
      target: { value: 'Conforme' },
    });
    fireEvent.click(within(dialog).getByLabelText('Urgente'));
    confirm(dialog, 'Confirmar resultado');
    expect(
      await within(dialog).findByText(
        'Escolha o caminho por onde o processo segue.',
      ),
    ).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText('Caminho'), {
      target: { value: 'x-1' },
    });
    confirm(dialog, 'Confirmar resultado');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([
      {
        kind: 'confirm',
        exit: 'x-1',
        values: { 'f-1': 'Conforme', 'f-2': true },
      },
    ]);
  });

  it('começa o formulário do `confirm` pelos valores iniciais que o processo calculou', async () => {
    const { runs, onResolved, dialog } = await renderDialog(
      fakeIncident({
        fields: [{ id: 'f-1', label: 'Parecer', type: 'text', required: true }],
        initialValues: { 'f-1': 'Conforme' },
      }),
    );

    choose(dialog, 'confirm');
    expect(
      (within(dialog).getByLabelText('Parecer') as HTMLInputElement).value,
    ).toBe('Conforme');
    confirm(dialog, 'Confirmar resultado');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([
      { kind: 'confirm', values: { 'f-1': 'Conforme' } },
    ]);
    expect(runs.resolutions[0]?.exit).toBeUndefined();
  });

  it('confirma sem valores quando a etapa não pede campos', async () => {
    const { runs, onResolved, dialog } = await renderDialog(fakeIncident());

    choose(dialog, 'confirm');
    expect(
      within(dialog).getByText(
        'A etapa não pede valores: ela conclui sem dados.',
      ),
    ).toBeTruthy();
    confirm(dialog, 'Confirmar resultado');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([{ kind: 'confirm', values: {} }]);
  });

  it('reatribui a um papel do espaço e antes pede a escolha dele', async () => {
    const { runs, onResolved, dialog } = await renderDialog(fakeIncident());

    choose(dialog, 'reassign');
    fireEvent.change(within(dialog).getByLabelText('Para quem'), {
      target: { value: 'role' },
    });
    confirm(dialog, 'Reatribuir');
    expect(
      await within(dialog).findByText('Escolha o papel ou a pessoa.'),
    ).toBeTruthy();

    const role = within(dialog).getByLabelText('Papel');
    await within(dialog).findByRole('option', { name: 'Financeiro' });
    fireEvent.change(role, { target: { value: 'r-fin' } });
    confirm(dialog, 'Reatribuir');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([
      { kind: 'reassign', assignee: { kind: 'role', id: 'r-fin' } },
    ]);
  });

  it('reatribui a qualquer membro com a permissão sem escolher mais nada', async () => {
    const { runs, onResolved, dialog } = await renderDialog(fakeIncident());

    choose(dialog, 'reassign');
    expect(within(dialog).queryByLabelText('Observação')).toBeNull();
    confirm(dialog, 'Reatribuir');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(runs.resolutions).toMatchObject([
      { kind: 'reassign', assignee: { kind: 'anyone', id: null } },
    ]);
    expect(runs.resolutions[0]?.note).toBeUndefined();
  });

  it('mostra a falha do serviço e repete a mesma chave ao tentar o mesmo pedido de novo', async () => {
    const { runs, onResolved, dialog } = await renderDialog(fakeIncident());
    const sent = keysSentTo(runs);

    confirm(dialog, 'Repetir etapa');
    expect(
      await within(dialog).findByText(
        'Não foi possível falar com o servidor. Confira a conexão e tente de novo.',
      ),
    ).toBeTruthy();
    confirm(dialog, 'Repetir etapa');

    await waitFor(() => expect(onResolved).toHaveBeenCalledTimes(1));
    expect(sent).toHaveLength(2);
    expect(sent[0]).toBe(sent[1]);
  });

  it('usa outra chave quando o pedido muda depois de uma falha', async () => {
    const { runs, dialog } = await renderDialog(fakeIncident());
    const sent = keysSentTo(runs);

    choose(dialog, 'skip');
    confirm(dialog, 'Pular etapa');
    await within(dialog).findByRole('alert');
    fireEvent.change(within(dialog).getByLabelText('Observação'), {
      target: { value: 'outra observação' },
    });
    confirm(dialog, 'Pular etapa');

    await waitFor(() => expect(sent).toHaveLength(2));
    expect(sent[0]).not.toBe(sent[1]);
  });

  it('explica que a pausa recusa a resolução', async () => {
    const { dialog } = await renderDialog(
      fakeIncident(),
      fakeRun({ lifecycle: 'paused' }),
    );

    confirm(dialog, 'Repetir etapa');

    expect(
      await within(dialog).findByText(
        'A execução está pausada, ou a pausa foi pedida: retome a execução para resolver a intervenção.',
      ),
    ).toBeTruthy();
  });

  it('mostra a recusa de intervenção já resolvida', async () => {
    const { runs, dialog } = await renderDialog(fakeIncident());
    runs.putIncident(fakeIncident({ state: 'resolved' }));

    confirm(dialog, 'Repetir etapa');

    expect(
      await within(dialog).findByText(
        'Esta intervenção já foi resolvida. Atualize a tela para ver a situação atual.',
      ),
    ).toBeTruthy();
  });

  it('mostra a recusa de resolução não permitida', async () => {
    const { runs, dialog } = await renderDialog(fakeIncident());
    runs.putIncident(fakeIncident({ allowedResolutions: ['skip'] }));

    confirm(dialog, 'Repetir etapa');

    expect(
      await within(dialog).findByText(
        'O serviço não permite esta resolução para esta intervenção. Atualize a tela e escolha outra.',
      ),
    ).toBeTruthy();
  });

  it('não deixa confirmar quando o serviço não permite nenhuma resolução', async () => {
    const { dialog } = await renderDialog(
      fakeIncident({ allowedResolutions: [] }),
    );

    const button = within(dialog).getByRole('button', { name: 'Resolver' });

    expect((button as HTMLButtonElement).disabled).toBe(true);
  });
});

describe('IncidentResolutionDialog com regra de exibição', () => {
  const incident = fakeIncident({
    stepName: 'Cadastrar',
    allowedResolutions: ['confirm'],
    fields: CONDITIONAL_FIELDS,
  });

  function confirmButton(dialog: HTMLElement): HTMLButtonElement {
    return within(dialog).getByRole('button', {
      name: 'Confirmar resultado',
    }) as HTMLButtonElement;
  }

  afterEach(() => {
    rulesLoad.stall = undefined;
  });

  it('confirma o resultado sem cobrar nem enviar o campo oculto, que volta com o valor', async () => {
    const { runs, onResolved, dialog } = await renderDialog(incident);
    const sent = vi.spyOn(runs, 'resolveIncident');
    const confirm = confirmButton(dialog);
    await waitFor(() => expect(confirm.disabled).toBe(false));
    const choose = (value: string) =>
      fireEvent.change(within(dialog).getByLabelText('Tipo'), {
        target: { value },
      });

    choose('PJ');
    fireEvent.change(within(dialog).getByLabelText('CNPJ'), {
      target: { value: '11' },
    });
    choose('PF');
    expect(within(dialog).queryByLabelText('CNPJ')).toBeNull();
    choose('PJ');
    expect(
      (within(dialog).getByLabelText('CNPJ') as HTMLInputElement).value,
    ).toBe('11');
    choose('PF');
    fireEvent.click(confirm);

    await waitFor(() => expect(onResolved).toHaveBeenCalled());
    expect(sent.mock.calls[0][0].values).toEqual({ 'f-1': 'PF' });
  });

  it('segura a confirmação enquanto as regras carregam', async () => {
    rulesLoad.stall = 'pending';
    const { dialog } = await renderDialog(incident);

    expect(confirmButton(dialog).disabled).toBe(true);
    expect(within(dialog).getByText(/Carregando as regras/)).toBeDefined();
  });

  it('avisa a falha do carregamento e libera depois de tentar de novo', async () => {
    rulesLoad.stall = 'failed';
    const { dialog } = await renderDialog(incident);
    const retry = await within(dialog).findByRole('button', {
      name: 'Tentar de novo',
    });
    expect(within(dialog).getByRole('alert')).toBeDefined();
    expect(confirmButton(dialog).disabled).toBe(true);

    rulesLoad.stall = undefined;
    fireEvent.click(retry);

    await waitFor(() => expect(confirmButton(dialog).disabled).toBe(false));
  });
});

describe('IncidentResolutionDialog com campo de arquivo', () => {
  const fileField = (required: boolean) => ({
    id: 'a1',
    label: 'Contrato',
    type: 'file' as const,
    required,
    file: { types: ['pdf' as const], maxBytes: 100 },
  });

  it('com o arquivo obrigatório, não confirma e explica o caminho', async () => {
    const { dialog } = await renderDialog(
      fakeIncident({ fields: [fileField(true)] }),
    );

    choose(dialog, 'confirm');

    expect(await within(dialog).findByText(/Use "Repetir etapa"/)).toBeTruthy();
    const button = within(dialog).getByRole('button', {
      name: 'Confirmar resultado',
    });
    expect((button as HTMLButtonElement).disabled).toBe(true);
    expect(within(dialog).queryByLabelText('Contrato')).toBeNull();
  });

  it('com o arquivo opcional, confirma sem ele e diz por quê', async () => {
    const { runs, dialog } = await renderDialog(
      fakeIncident({ fields: [fileField(false)] }),
    );

    choose(dialog, 'confirm');
    expect(
      await within(dialog).findByText(/a confirmação não recebe arquivo/),
    ).toBeTruthy();
    confirm(dialog, 'Confirmar resultado');

    await waitFor(() =>
      expect(runs.resolutions).toMatchObject([{ kind: 'confirm', values: {} }]),
    );
  });
});
