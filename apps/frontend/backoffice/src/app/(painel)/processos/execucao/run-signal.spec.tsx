import { fireEvent, screen, within } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import {
  fakeRun,
  fakeRunApi,
  fakeSignalActivation,
} from '@/shared/api/run-api-fake';
import { runRefusal } from '@/shared/api/run-api-fake-rules';
import type { RunData } from '@/shared/api/run-contract';

import { payloadOfText } from '../document-payload';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
import { mockReactFlow } from '../react-flow-test-setup';
import { RunDiagram } from './run-diagram';
import { renderRunScreen } from './run-screen-test-kit';

mockReactFlow();

const DRAWING = payloadOfText(
  serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph: {
      nodes: [
        block({ id: 'start', type: 'start', data: { label: 'Início' } }),
        block({
          id: 'wait',
          type: 'wait-event',
          data: {
            label: 'Aguardar o pagamento',
            eventName: 'pagamento-confirmado',
          },
        }),
        block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
      ],
      edges: [
        link({ source: 'start', target: 'wait' }),
        link({ source: 'wait', target: 'end' }),
      ],
    },
  }),
);
const REGISTER = { name: 'Registrar sinal' };
const SIGNAL_STEP = { step: 'wait', stepName: 'Aguardar o pagamento' };

function waitingRun(overrides: Partial<RunData> = {}): RunData {
  return fakeRun({
    activations: [fakeSignalActivation({ ...SIGNAL_STEP })],
    ...overrides,
  });
}

async function renderWaitingRun(run: RunData, permissions?: readonly string[]) {
  const runs = fakeRunApi([run]);
  renderRunScreen({
    runs,
    permissions,
    processes: fakeProcessApi([
      {
        id: 'p-1',
        name: 'Compras',
        versions: [{ document: DRAWING ?? {} }],
      },
    ]),
    children: <RunDiagram runId="run-1" />,
  });
  fireEvent.click(
    await screen.findByRole('group', {
      name: /Aguardar o pagamento, etapa atual$/,
    }),
  );
  return runs;
}

describe('RunDiagram: etapa que espera um sinal', () => {
  it('mostra no painel do bloco o evento esperado e registra o sinal para quem tem executions:manage', async () => {
    const runs = await renderWaitingRun(waitingRun());

    const section = await screen.findByRole('region', { name: 'Sinal' });
    expect(
      within(section).getByText('Espera o evento "pagamento-confirmado".'),
    ).toBeTruthy();
    fireEvent.click(within(section).getByRole('button', REGISTER));
    const dialog = await screen.findByRole('dialog', REGISTER);
    fireEvent.click(within(dialog).getByRole('button', REGISTER));

    expect(
      await screen.findByText(
        'Sinal registrado. A etapa segue quando o processo aplicar o sinal.',
      ),
    ).toBeTruthy();
    expect(runs.signals).toMatchObject([
      {
        runId: 'run-1',
        activationId: 'token-3',
        eventName: 'pagamento-confirmado',
      },
    ]);
  });

  it('mostra no painel do bloco cada sinal que a etapa escuta', async () => {
    const listening = {
      ...SIGNAL_STEP,
      activationId: 'token-3',
      signalName: 'parada.geral',
    };
    await renderWaitingRun(
      waitingRun({
        signalSubscriptions: [
          { ...listening, exception: null },
          {
            ...listening,
            signalName: null,
            exception: { id: 'x-any', name: 'Aviso', interrupting: false },
          },
        ],
      }),
    );

    const section = await screen.findByRole('region', { name: 'Sinal' });

    expect(
      within(section).getByText('Aguarda o sinal "parada.geral".'),
    ).toBeTruthy();
    expect(
      within(section).getByText(
        'Aguarda qualquer sinal pela borda "Aviso", sem interromper a atividade.',
      ),
    ).toBeTruthy();
  });

  it('sem executions:manage, mostra a espera e não oferece o registro', async () => {
    await renderWaitingRun(waitingRun(), ['executions:read']);

    const section = await screen.findByRole('region', { name: 'Sinal' });

    expect(
      within(section).getByText('Espera o evento "pagamento-confirmado".'),
    ).toBeTruthy();
    expect(screen.queryByRole('button', REGISTER)).toBeNull();
  });

  it('com a execução pausada, ainda oferece o registro', async () => {
    await renderWaitingRun(waitingRun({ lifecycle: 'paused' }));

    const section = await screen.findByRole('region', { name: 'Sinal' });

    expect(within(section).getByRole('button', REGISTER)).toBeTruthy();
  });

  it('em cancelamento, não oferece o registro', async () => {
    await renderWaitingRun(waitingRun({ lifecycle: 'cancelling' }));

    const section = await screen.findByRole('region', { name: 'Sinal' });

    expect(within(section).queryByRole('button', REGISTER)).toBeNull();
  });

  it('a recusa do serviço aparece no diálogo e nada é avisado', async () => {
    const runs = await renderWaitingRun(waitingRun());
    const section = await screen.findByRole('region', { name: 'Sinal' });
    runs.failNext(
      'sendSignal',
      runRefusal({ status: 409, code: 'activation_not_waiting' }),
    );

    fireEvent.click(within(section).getByRole('button', REGISTER));
    const dialog = await screen.findByRole('dialog', REGISTER);
    fireEvent.click(within(dialog).getByRole('button', REGISTER));

    expect((await within(dialog).findByRole('alert')).textContent).toContain(
      'A etapa não espera mais este evento.',
    );
    expect(runs.signals).toHaveLength(1);
    expect(screen.queryByText(/Sinal registrado\. A etapa segue/)).toBeNull();
  });
});
