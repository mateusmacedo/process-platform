import { screen, within } from '@testing-library/react';

import {
  fakeActivityFailedIncident,
  fakeUncertainEffectIncident,
} from '@/shared/api/run-activity-fake';

import { renderIncidents, runsWithIncidents } from './incident-test-kit';

describe('IncidentList: atividade automática', () => {
  it('lista a atividade que falhou, com o motivo, e o efeito incerto, com o aviso de conferir no destino', async () => {
    const runs = runsWithIncidents([
      fakeActivityFailedIncident({ detail: { code: 'invalid_destination' } }),
      fakeUncertainEffectIncident({
        incidentId: 'inc-2',
        stepName: 'Cobrar o cliente',
      }),
    ]);
    renderIncidents({ runs });

    const table = await screen.findByRole('table', {
      name: 'Intervenções abertas',
    });

    expect(
      within(table).getByText(
        'A atividade automática falhou e não será repetida sozinha. O destino da conexão foi recusado.',
      ),
    ).toBeTruthy();
    expect(
      within(table).getByText(
        'Não se sabe se o efeito aconteceu: confira no destino antes de repetir.',
      ),
    ).toBeTruthy();
  });

  it('oferece resolver as duas origens novas quando o serviço permite alguma resolução', async () => {
    const runs = runsWithIncidents([
      fakeActivityFailedIncident(),
      fakeUncertainEffectIncident({ incidentId: 'inc-2' }),
    ]);
    renderIncidents({ runs });

    await screen.findByRole('table', { name: 'Intervenções abertas' });

    expect(
      await screen.findAllByRole('button', {
        name: /Resolver a intervenção de/,
      }),
    ).toHaveLength(2);
  });
});
