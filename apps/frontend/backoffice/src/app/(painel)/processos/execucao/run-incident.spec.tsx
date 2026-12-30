import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import {
  fakeIncidentActivation,
  fakeRun,
  fakeRunApi,
} from '@/shared/api/run-api-fake';
import type { RunData } from '@/shared/api/run-contract';
import { fakeIncident } from '@/shared/api/run-incident-fake';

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
          id: 'step-1',
          type: 'human-task',
          data: { label: 'Revisar contrato' },
        }),
        block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
      ],
      edges: [
        link({ source: 'start', target: 'step-1' }),
        link({ source: 'step-1', target: 'end' }),
      ],
    },
  }),
);
const STOPPED_RUN = fakeRun({ activations: [fakeIncidentActivation()] });
const OPEN_LINK = { name: 'Abrir as intervenções' };

async function renderStoppedRun(run: RunData) {
  const runs = fakeRunApi([run]);
  runs.putIncident(fakeIncident());
  renderRunScreen({
    runs,
    processes: fakeProcessApi([
      {
        id: 'p-1',
        name: 'Compras',
        versions: [{ document: DRAWING ?? {} }],
      },
    ]),
    children: <RunDiagram runId="run-1" />,
  });
  return runs;
}

describe('RunDiagram: etapa parada num incidente', () => {
  it('diz que a execução precisa de intervenção e leva à tela das intervenções', async () => {
    await renderStoppedRun(STOPPED_RUN);

    expect(await screen.findByText('Precisa de intervenção')).toBeTruthy();
    const notice = screen.getByText(/Há etapas paradas/);
    expect(
      within(notice).getByRole('link', OPEN_LINK).getAttribute('href'),
    ).toBe('/processos/intervencoes?espaco=w-1');
  });

  it('mostra no painel do bloco a causa do incidente da etapa', async () => {
    await renderStoppedRun(STOPPED_RUN);

    fireEvent.click(
      await screen.findByRole('group', {
        name: /Revisar contrato, etapa atual$/,
      }),
    );

    const section = await screen.findByRole('region', { name: 'Intervenção' });
    expect(
      within(section).getByText(/Parou e espera uma pessoa resolver/),
    ).toBeTruthy();
    await waitFor(() =>
      expect(
        within(section).getByText(/O prazo da tarefa venceu sem decisão\./),
      ).toBeTruthy(),
    );
    expect(
      within(section).getByRole('link', OPEN_LINK).getAttribute('href'),
    ).toBe('/processos/intervencoes?espaco=w-1');
  });

  it('não avisa de intervenção quando nenhuma etapa parou', async () => {
    await renderStoppedRun(
      fakeRun({
        activations: [
          {
            activationId: 'token-1',
            taskId: 'run-1.a-1',
            step: 'step-1',
            stepName: 'Revisar contrato',
            waiting: 'person',
            milestone: null,
          },
        ],
      }),
    );

    expect(
      await screen.findByRole('group', {
        name: /Revisar contrato, etapa atual$/,
      }),
    ).toBeTruthy();
    expect(screen.queryByText('Precisa de intervenção')).toBeNull();
    expect(screen.queryByText(/Há etapas paradas/)).toBeNull();
  });
});
