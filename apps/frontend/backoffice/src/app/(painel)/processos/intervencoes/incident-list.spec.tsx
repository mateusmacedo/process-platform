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
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { fakeIncident } from '@/shared/api/run-incident-fake';
import { testSession } from '@/shared/process/process-providers-test-kit';

import { IncidentList } from './incident-list';
import { renderIncidents, runsWithIncidents } from './incident-test-kit';

describe('IncidentList', () => {
  it('lista as intervenções abertas, com a etapa, a causa, o cartão e o link da execução', async () => {
    const runs = runsWithIncidents([
      fakeIncident(),
      fakeIncident({
        incidentId: 'inc-2',
        stepName: 'Aprovar pagamento',
        cause: 'capacity-expired',
      }),
      fakeIncident({ incidentId: 'inc-3', state: 'resolved' }),
    ]);
    renderIncidents({ runs });

    const table = await screen.findByRole('table', {
      name: 'Intervenções abertas',
    });
    const rows = within(table).getAllByRole('row');
    expect(rows).toHaveLength(3);
    expect(within(table).getByText('Revisar contrato')).toBeTruthy();
    expect(
      within(table).getByText('O prazo da tarefa venceu sem decisão.'),
    ).toBeTruthy();
    expect(
      within(table).getByText(
        'O prazo da espera por vaga venceu e a coluna do marco continuou cheia.',
      ),
    ).toBeTruthy();
    const card = await within(table).findAllByRole('link', {
      name: 'CP-1 Pedido de compra',
    });
    expect(card[0]?.getAttribute('href')).toBe(
      '/quadro?quadro=board-1&card=CP-1&espaco=w-1',
    );
    const run = within(table).getAllByRole('link', {
      name: /Ver o diagrama da execução/,
    });
    expect(run[0]?.getAttribute('href')).toBe(
      '/processos/execucao?run=run-1&espaco=w-1',
    );
  });

  it('pede só os incidentes abertos do workspace', async () => {
    const runs = runsWithIncidents();
    const listIncidents = vi.spyOn(runs, 'listIncidents');
    renderIncidents({ runs });

    await screen.findByRole('table');

    expect(listIncidents).toHaveBeenCalledWith({
      workspaceId: 'w-1',
      state: 'open',
      cursor: undefined,
    });
  });

  it('sem intervenções, diz que nenhuma está aberta e leva às execuções', async () => {
    renderIncidents({ runs: runsWithIncidents([]) });

    expect(await screen.findByText('Nenhuma intervenção aberta.')).toBeTruthy();
    expect(
      screen.getByText(
        'Uma etapa vira intervenção quando para e espera uma pessoa: o prazo de uma tarefa venceu, o prazo da espera por vaga venceu, uma execução filha falhou ou uma atividade automática falhou ou ficou com o efeito incerto.',
      ),
    ).toBeTruthy();
    const link = screen.getByRole('link', { name: 'Ver as execuções' });
    expect(link.getAttribute('href')).toBe('/processos/execucao?espaco=w-1');
  });

  it('mostra a falha da leitura e lê de novo com "Tentar de novo"', async () => {
    const runs = runsWithIncidents();
    runs.failNext('listIncidents', failed({ kind: 'server', status: 500 }));
    renderIncidents({ runs });

    expect(
      await screen.findByText('Não foi possível carregar as intervenções.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByRole('table')).toBeTruthy();
  });

  it('carrega mais intervenções quando há outra página', async () => {
    const runs = runsWithIncidents([
      fakeIncident(),
      fakeIncident({ incidentId: 'inc-2', stepName: 'Segunda etapa' }),
    ]);
    runs.setPageSize(1);
    renderIncidents({ runs });

    await screen.findByText('Revisar contrato');
    expect(screen.queryByText('Segunda etapa')).toBeNull();
    fireEvent.click(
      screen.getByRole('button', { name: 'Carregar mais intervenções' }),
    );

    expect(await screen.findByText('Segunda etapa')).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Carregar mais intervenções' }),
    ).toBeNull();
  });

  it('com executions:manage, oferece resolver só a quem a intervenção permite', async () => {
    const runs = runsWithIncidents([
      fakeIncident(),
      fakeIncident({
        incidentId: 'inc-2',
        stepName: 'Sem resolução',
        allowedResolutions: [],
      }),
    ]);
    renderIncidents({ runs });

    await screen.findByRole('table');

    expect(
      screen.getByRole('button', {
        name: 'Resolver a intervenção de Revisar contrato',
      }),
    ).toBeTruthy();
    expect(
      screen.queryByRole('button', {
        name: 'Resolver a intervenção de Sem resolução',
      }),
    ).toBeNull();
  });

  it('só com executions:read, lista e avisa que resolver pede executions:manage', async () => {
    renderIncidents({ permissions: ['executions:read'] });

    await screen.findByRole('table');

    expect(screen.queryByRole('button', { name: /Resolver/ })).toBeNull();
    expect(
      screen.getByText(/pede a permissão de gerir execuções/),
    ).toBeTruthy();
  });

  it('lê de novo e avisa quando o serviço aceita a resolução', async () => {
    const runs = runsWithIncidents();
    renderIncidents({ runs });

    fireEvent.click(
      await screen.findByRole('button', {
        name: 'Resolver a intervenção de Revisar contrato',
      }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Resolver: Revisar contrato',
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Repetir etapa' }),
    );

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(await screen.findByText('Nenhuma intervenção aberta.')).toBeTruthy();
    expect(
      screen.getByText(/Resolução registrada\. A etapa segue quando/),
    ).toBeTruthy();
    expect(runs.resolutions).toMatchObject([
      {
        workspaceId: 'w-1',
        runId: 'run-1',
        incidentId: 'inc-1',
        kind: 'retry',
      },
    ]);
  });

  it('pede a escolha de um espaço de trabalho quando não há nenhum ativo', () => {
    render(
      <SessionProvider value={testSession(null)}>
        <PanelApiProvider value={{ runs: fakeRunApi() } as unknown as PanelApi}>
          <IncidentList />
        </PanelApiProvider>
      </SessionProvider>,
    );

    expect(
      screen.getByText(
        'Escolha um espaço de trabalho para ver as intervenções.',
      ),
    ).toBeTruthy();
  });

  it('lista duas execuções com o mesmo `incidentId` e resolve a segunda com a execução certa', async () => {
    const runs = fakeRunApi([fakeRun(), fakeRun({ runId: 'run-2' })]);
    runs.putIncident(
      fakeIncident({
        runId: 'run-1',
        incidentId: 'incident-1',
        stepName: 'Primeira etapa',
      }),
    );
    runs.putIncident(
      fakeIncident({
        runId: 'run-2',
        incidentId: 'incident-1',
        stepName: 'Segunda etapa',
      }),
    );
    const errors = vi
      .spyOn(console, 'error')
      .mockImplementation(() => undefined);
    renderIncidents({ runs });

    const table = await screen.findByRole('table');
    expect(within(table).getAllByRole('row')).toHaveLength(3);
    fireEvent.click(
      screen.getByRole('button', {
        name: 'Resolver a intervenção de Segunda etapa',
      }),
    );
    const dialog = await screen.findByRole('dialog', {
      name: 'Resolver: Segunda etapa',
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Repetir etapa' }),
    );

    await waitFor(() => expect(runs.resolutions).toHaveLength(1));
    expect(runs.resolutions[0]).toMatchObject({
      runId: 'run-2',
      incidentId: 'incident-1',
      kind: 'retry',
    });
    expect(await screen.findByText('Primeira etapa')).toBeTruthy();
    await waitFor(() => expect(screen.queryByText('Segunda etapa')).toBeNull());
    expect(errors.mock.calls.flat().join(' ')).not.toContain('same key');
    errors.mockRestore();
  });
});
