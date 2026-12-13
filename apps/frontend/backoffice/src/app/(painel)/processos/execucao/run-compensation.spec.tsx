import { fireEvent, screen, within } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { fakePending } from '@/shared/api/run-api-fake-rules';
import { fakeCompensationActivation } from '@/shared/api/run-compensation-fake';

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
const UNDOING = fakeRun({
  lifecycle: 'cancelling',
  pending: fakePending('cancel'),
  activations: [fakeCompensationActivation()],
  stepStates: {
    states: new Map([
      ['start', 'done'],
      ['step-1', 'done'],
    ]),
    takenExits: new Set(['start:out']),
  },
});

function renderUndoing() {
  renderRunScreen({
    runs: fakeRunApi([UNDOING]),
    processes: fakeProcessApi([
      {
        id: 'p-1',
        name: 'Compras',
        versions: [{ document: DRAWING ?? {} }],
      },
    ]),
    children: <RunDiagram runId="run-1" />,
  });
}

describe('RunDiagram: processo cancelado que desfaz etapas', () => {
  it('diz no status da execução que ela desfaz etapas, e não só que está em cancelamento', async () => {
    renderUndoing();

    expect(await screen.findByText('Desfazendo etapas')).toBeTruthy();
    expect(screen.queryByText('Em cancelamento')).toBeNull();
  });

  it('mostra no painel da etapa concluída a compensação que a desfaz, sem marcar a etapa como em curso', async () => {
    renderUndoing();

    fireEvent.click(
      await screen.findByRole('group', {
        name: 'Tarefa humana: Revisar contrato, concluída',
      }),
    );

    const section = await screen.findByRole('region', { name: 'Compensação' });
    expect(
      within(section).getByText(
        'Desfazendo esta etapa: a tarefa "Desfazer: Revisar contrato" está em curso.',
      ),
    ).toBeTruthy();
    const panel = screen.getByRole('complementary', {
      name: 'Revisar contrato',
    });
    expect(within(panel).getByText('Concluída')).toBeTruthy();
    expect(within(panel).queryByText('Etapa atual')).toBeNull();
  });
});
