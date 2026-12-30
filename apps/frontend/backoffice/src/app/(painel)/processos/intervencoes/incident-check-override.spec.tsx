import {
  fireEvent,
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { failed } from '@/shared/api/api-result';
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
  PROCESS_PERMISSION_NAMES,
  TEST_WORKSPACE_ID,
  testSession,
} from '@/shared/process/process-providers-test-kit';
import { WorkspaceDirectoryProvider } from '@/shared/process/workspace-directory';

import { IncidentResolutionDialog } from './incident-resolution-dialog';
import { DIRECTORY } from './incident-test-kit';

const OVERRIDE = 'executions:override-check';
const REFUSAL = 'CNPJ não encontrado.';
const CONFIRM = 'Confirmar resultado';
const ANYWAY = 'Concluir mesmo assim';

const CHECK = {
  connectionId: 'conn-1',
  path: '/cnpj/{valor}',
  message: REFUSAL,
  whenUnavailable: 'block',
} as const;

const INCIDENT = fakeIncident({
  allowedResolutions: ['confirm'],
  fields: [
    { id: 'f-1', label: 'CNPJ', type: 'text', required: true, check: CHECK },
  ],
});

interface Rendered {
  readonly runs: FakeRunApi;
  readonly dialog: HTMLElement;
  readonly sent: Array<{ readonly key: string; readonly override?: unknown }>;
}

interface RenderParams {
  readonly incident?: IncidentData;
  readonly permissions?: readonly string[];
}

/** A conferência barra toda confirmação, como o serviço faz sem a exceção. */
async function renderRefused({
  incident = INCIDENT,
  permissions = [...PROCESS_PERMISSION_NAMES, OVERRIDE],
}: RenderParams = {}): Promise<Rendered> {
  const runs = fakeRunApi([fakeRun()]);
  runs.putIncident(incident);
  const sent: Rendered['sent'] = [];
  vi.spyOn(runs, 'resolveIncident').mockImplementation(async (received) => {
    sent.push({
      key: received.idempotencyKey,
      override: received.override,
    });
    return failed({
      kind: 'invalid',
      status: 422,
      problem: {
        type: 'field_check_refused',
        title: 'Valor recusado',
        status: 422,
        fields: [{ name: 'f-1', message: REFUSAL }],
      },
    });
  });
  render(
    <SessionProvider value={testSession(TEST_WORKSPACE_ID, permissions)}>
      <PanelApiProvider value={{ runs } as unknown as PanelApi}>
        <WorkspaceDirectoryProvider
          source={{
            workspaceId: 'w-1',
            reader: {
              workspace: vi.fn(async () => ({
                ok: true as const,
                value: DIRECTORY,
              })),
            },
          }}
        >
          <IncidentResolutionDialog
            incident={incident}
            workspaceId="w-1"
            onClose={vi.fn()}
            onResolved={vi.fn()}
          />
        </WorkspaceDirectoryProvider>
      </PanelApiProvider>
    </SessionProvider>,
  );
  const dialog = await screen.findByRole('dialog', {
    name: `Resolver: ${incident.stepName}`,
  });
  return { runs, dialog, sent };
}

function typeValue(dialog: HTMLElement, value: string): void {
  fireEvent.change(within(dialog).getByRole('textbox', { name: /^CNPJ/ }), {
    target: { value },
  });
}

function press(dialog: HTMLElement, name: string): void {
  fireEvent.click(within(dialog).getByRole('button', { name }));
}

async function refuse(dialog: HTMLElement, sent: Rendered['sent']) {
  typeValue(dialog, '123');
  await waitFor(() =>
    expect(
      within(dialog)
        .getByRole('button', { name: CONFIRM })
        .hasAttribute('disabled'),
    ).toBe(false),
  );
  press(dialog, CONFIRM);
  await waitFor(() => expect(sent).toHaveLength(1));
  await within(dialog).findByText(REFUSAL);
}

function justify(dialog: HTMLElement, text: string): void {
  fireEvent.change(
    within(dialog).getByRole('textbox', { name: 'Justificativa' }),
    { target: { value: text } },
  );
}

function acknowledge(dialog: HTMLElement): void {
  fireEvent.click(
    within(dialog).getByRole('checkbox', {
      name: 'Confirmo concluir sem a conferência por API',
    }),
  );
}

describe('IncidentResolutionDialog: exceção à conferência', () => {
  it('só oferece a exceção depois da recusa, que aponta o campo', async () => {
    const { dialog, sent } = await renderRefused();
    expect(within(dialog).queryByRole('group', { name: ANYWAY })).toBeNull();

    await refuse(dialog, sent);

    expect(within(dialog).getByText(REFUSAL).getAttribute('role')).toBe(
      'alert',
    );
    expect(within(dialog).getByRole('group', { name: ANYWAY })).toBeTruthy();
  });

  it('sem a permissão, diz a quem pedir e não oferece a exceção', async () => {
    const { dialog, sent } = await renderRefused({
      permissions: PROCESS_PERMISSION_NAMES,
    });

    await refuse(dialog, sent);

    expect(within(dialog).queryByRole('group', { name: ANYWAY })).toBeNull();
    expect(within(dialog).getByText(/Só quem tem a permissão/)).toBeTruthy();
  });

  it.each([
    ['9 caracteres úteis', '  123456789  '],
    ['501 caracteres', 'a'.repeat(501)],
  ])('não envia a exceção com %s', async (_case, text) => {
    const { dialog, sent } = await renderRefused();
    await refuse(dialog, sent);
    justify(dialog, text);
    acknowledge(dialog);

    press(dialog, ANYWAY);

    expect(
      within(dialog).getByText(
        'Escreva a justificativa, de 10 a 500 caracteres.',
      ),
    ).toBeTruthy();
    expect(sent).toHaveLength(1);
  });

  it.each([
    ['10 caracteres', '  1234567890  ', '1234567890'],
    ['500 caracteres', 'a'.repeat(500), 'a'.repeat(500)],
  ])(
    'envia sem os espaços das pontas a justificativa de %s',
    async (_case, text, expected) => {
      const { dialog, sent } = await renderRefused();
      await refuse(dialog, sent);
      justify(dialog, text);
      acknowledge(dialog);

      press(dialog, ANYWAY);

      await waitFor(() => expect(sent).toHaveLength(2));
      expect(sent[1]?.override).toEqual({ justification: expected });
    },
  );

  it('usa outra chave quando a justificativa muda e a mesma ao repetir', async () => {
    const { dialog, sent } = await renderRefused();
    await refuse(dialog, sent);
    justify(dialog, 'API fora do contrato');
    acknowledge(dialog);
    press(dialog, ANYWAY);
    await waitFor(() => expect(sent).toHaveLength(2));
    await within(dialog).findByRole('button', { name: ANYWAY });

    press(dialog, ANYWAY);
    await waitFor(() => expect(sent).toHaveLength(3));
    justify(dialog, 'Conferido por telefone');
    press(dialog, ANYWAY);
    await waitFor(() => expect(sent).toHaveLength(4));

    expect(sent[1]?.key).not.toBe(sent[0]?.key);
    expect(sent[2]?.key).toBe(sent[1]?.key);
    expect(sent[3]?.key).not.toBe(sent[2]?.key);
  });

  it('apaga a recusa e a exceção quando o valor muda', async () => {
    const { dialog, sent } = await renderRefused();
    await refuse(dialog, sent);
    justify(dialog, 'API fora do contrato');
    acknowledge(dialog);

    typeValue(dialog, '456');

    expect(within(dialog).queryByText(REFUSAL)).toBeNull();
    expect(within(dialog).queryByRole('group', { name: ANYWAY })).toBeNull();
    press(dialog, CONFIRM);
    await waitFor(() => expect(sent).toHaveLength(2));
    expect(sent[1]?.override).toBeUndefined();
  });

  it('impede a confirmação quando a linha exige arquivo', async () => {
    const { dialog } = await renderRefused({
      incident: fakeIncident({
        allowedResolutions: ['confirm'],
        fields: [
          {
            id: 'g',
            label: 'Sócios',
            type: 'group',
            required: true,
            fields: [
              { id: 's1', label: 'Nome', type: 'text', required: false },
              {
                id: 's2',
                label: 'Contrato',
                type: 'file',
                required: true,
                file: { types: ['pdf'], maxBytes: 1000 },
              },
            ],
          },
        ],
      }),
    });

    expect(
      within(dialog).queryByLabelText(/Contrato/, { selector: 'input' }),
    ).toBeNull();
    expect(
      within(dialog)
        .getByRole('button', { name: CONFIRM })
        .hasAttribute('disabled'),
    ).toBe(true);
  });
});
