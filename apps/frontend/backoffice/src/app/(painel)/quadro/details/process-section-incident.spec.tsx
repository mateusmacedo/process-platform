import { screen, waitFor } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import {
  type FakeRunApi,
  fakeIncidentActivation,
  fakeRun,
  fakeRunApi,
} from '@/shared/api/run-api-fake';
import type { RunData } from '@/shared/api/run-contract';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import { fakeIncident } from '@/shared/api/run-incident-fake';

import type { BoardCard, CardCapacityWait } from '../model/board';
import { ProcessSection } from './process-section';
import {
  ALL_PROCESS_PERMISSIONS,
  fakeProcessCommands,
  renderProcessScreen,
} from './process-section-test-kit';

const RESERVED: BoardCard = {
  id: 'card-1',
  title: 'Pedido de compra',
  run: { runId: 'run-1', startPending: false },
};
const STOPPED_RUN = fakeRun({ activations: [fakeIncidentActivation()] });
const OPEN_LINK = { name: 'Abrir as intervenções' };
const GENERIC_CAUSE =
  'A etapa "Revisar contrato" parou e espera uma pessoa resolver.';

interface ScreenParams {
  readonly run?: RunData;
  /** O falso do `run` já montado, com a execução dentro; sem ele, o teste monta um com `run`. */
  readonly runs?: FakeRunApi;
  readonly card?: BoardCard;
  readonly incidents?: readonly IncidentData[];
  readonly permissions?: readonly string[];
}

function renderIncidentSection(params: ScreenParams = {}) {
  const {
    run = STOPPED_RUN,
    card = RESERVED,
    incidents = [fakeIncident()],
    permissions = ALL_PROCESS_PERMISSIONS,
  } = params;
  const runs = params.runs ?? fakeRunApi([run]);
  for (const incident of incidents) {
    runs.putIncident(incident);
  }
  renderProcessScreen({
    runs,
    permissions,
    children: (
      <ProcessSection
        card={card}
        commands={fakeProcessCommands()}
        onOpenCard={vi.fn()}
      />
    ),
  });
  return { runs };
}

describe('ProcessSection: etapa que parou e precisa de intervenção', () => {
  it('diz que precisa de intervenção, com a causa do incidente e o caminho para a tela', async () => {
    renderIncidentSection();

    expect(await screen.findByText('Precisa de intervenção')).toBeTruthy();
    expect(
      await screen.findByText(
        `${GENERIC_CAUSE} O prazo da tarefa venceu sem decisão.`,
      ),
    ).toBeTruthy();
    expect(
      screen.getByText(/Resolva a intervenção na tela "Intervenções"/),
    ).toBeTruthy();
    const links = screen.getAllByRole('link', OPEN_LINK);
    expect(links.length).toBeGreaterThan(0);
    for (const link of links) {
      expect(link.getAttribute('href')).toBe(
        '/processos/intervencoes?espaco=w-1',
      );
    }
  });

  it('mostra na etapa a causa e o link para as intervenções', async () => {
    renderIncidentSection();

    const step = (await screen.findAllByText('Revisar contrato'))[0]?.closest(
      'li',
    );

    expect(step?.textContent).toContain(
      'Parou e espera uma pessoa resolver a intervenção.',
    );
    await waitFor(() =>
      expect(step?.textContent).toContain(
        'O prazo da tarefa venceu sem decisão.',
      ),
    );
    expect(step?.querySelector('a')?.getAttribute('href')).toBe(
      '/processos/intervencoes?espaco=w-1',
    );
  });

  it('sem o incidente lido, fica com a frase geral', async () => {
    const { runs } = renderIncidentSection();
    runs.failNext('listIncidents', failed({ kind: 'server', status: 500 }));

    expect(await screen.findByText('Precisa de intervenção')).toBeTruthy();
    await waitFor(() => expect(screen.getByText(GENERIC_CAUSE)).toBeTruthy());
  });

  it('diz de quem é a resolução quando quem vê não gere execuções', async () => {
    renderIncidentSection({ permissions: ['executions:read'] });

    expect(
      await screen.findByText(
        'Quem pode gerir execuções neste espaço resolve a intervenção na tela "Intervenções".',
      ),
    ).toBeTruthy();
  });

  it('dá a cada etapa parada a causa do incidente dela', async () => {
    const run = fakeRun({
      activations: [
        fakeIncidentActivation(),
        fakeIncidentActivation({
          activationId: 'token-2',
          step: 'step-2',
          stepName: 'Chamar fornecedor',
          incidentId: 'inc-2',
        }),
      ],
    });
    renderIncidentSection({
      run,
      incidents: [
        fakeIncident(),
        fakeIncident({
          incidentId: 'inc-2',
          activationId: 'token-2',
          step: 'step-2',
          stepName: 'Chamar fornecedor',
          cause: 'child-failed',
        }),
      ],
    });

    expect(
      await screen.findByText(
        'As etapas "Revisar contrato" e "Chamar fornecedor" pararam e esperam uma pessoa resolver. O prazo da tarefa venceu sem decisão. A execução filha falhou ou foi cancelada.',
      ),
    ).toBeTruthy();
  });

  it('vale mais que a espera por vaga vencida do mesmo processo e guarda os instantes dela', async () => {
    const wait: CardCapacityWait = {
      columnId: 'review',
      milestone: 'Em análise',
      runId: 'run-1',
      since: '2026-12-12T10:00:00.000Z',
      deadline: '2026-12-13T10:00:00.000Z',
      state: 'expired',
    };
    renderIncidentSection({
      card: { ...RESERVED, capacityWait: wait },
      incidents: [fakeIncident({ cause: 'capacity-expired' })],
    });

    expect(await screen.findByText('Precisa de intervenção')).toBeTruthy();
    expect(screen.getByText('Na fila desde:')).toBeTruthy();
    expect(screen.getByText('Prazo da espera:')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Tentar de novo' })).toBeNull();
  });

  it('não lê incidentes quando nenhuma etapa parou', async () => {
    const runs = fakeRunApi([fakeRun()]);
    const listIncidents = vi.spyOn(runs, 'listIncidents');
    renderIncidentSection({ runs, incidents: [] });

    expect(await screen.findByText(/Aguardando (sua )?decisão/)).toBeTruthy();

    expect(listIncidents).not.toHaveBeenCalled();
  });
});
