import { fakeIncidentActivation, fakeRun } from '@/shared/api/run-api-fake';
import { incidentKeyOf } from '@/shared/api/run-incident-contract';
import { fakeIncident } from '@/shared/api/run-incident-fake';

import { incidentWaitsOf } from './incident-wait';

describe('incidentKeyOf', () => {
  it('une a execução e o incidente, porque o `incidentId` se repete entre execuções', () => {
    const first = fakeIncident({ runId: 'run-1', incidentId: 'incident-1' });
    const second = fakeIncident({ runId: 'run-2', incidentId: 'incident-1' });

    expect(incidentKeyOf(first)).toBe('run-1/incident-1');
    expect(incidentKeyOf(first)).not.toBe(incidentKeyOf(second));
  });
});

describe('incidentWaitsOf', () => {
  const STOPPED = fakeRun({
    activations: [fakeIncidentActivation({ incidentId: 'incident-1' })],
  });

  it('liga a etapa ao incidente da própria execução', () => {
    const own = fakeIncident({
      runId: 'run-1',
      incidentId: 'incident-1',
      cause: 'child-failed',
    });

    const [wait] = incidentWaitsOf(STOPPED, [own]);

    expect(wait?.incident).toBe(own);
  });

  it('não liga a etapa ao incidente de outra execução com o mesmo `incidentId`', () => {
    const foreign = fakeIncident({
      runId: 'run-9',
      incidentId: 'incident-1',
      cause: 'child-failed',
    });

    const [wait] = incidentWaitsOf(STOPPED, [foreign]);

    expect(wait?.incident).toBeUndefined();
  });
});
