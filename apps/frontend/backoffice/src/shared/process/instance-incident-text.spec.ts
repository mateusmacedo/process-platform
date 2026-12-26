import { fakeIncident } from '@/shared/api/run-incident-fake';

import { resolutionHelp } from './incident-text';
import { incidentResolutionHelp } from './instance-incident-text';

const CAUSE = 'task-expired';
const EXPIRED_INSTANCE = fakeIncident({
  cause: CAUSE,
  repetition: { mode: 'parallel', number: 2, total: 3 },
});

describe('incidentResolutionHelp', () => {
  it('diz que pular deixa a posição da instância vazia', () => {
    expect(
      incidentResolutionHelp({ kind: 'skip', incident: EXPIRED_INSTANCE }),
    ).toContain('a posição dela fica vazia');
  });

  it('diz que confirmar conclui a instância e repetir a abre no mesmo lugar', () => {
    expect(
      incidentResolutionHelp({ kind: 'confirm', incident: EXPIRED_INSTANCE }),
    ).toContain('A instância conclui');
    expect(
      incidentResolutionHelp({ kind: 'retry', incident: EXPIRED_INSTANCE }),
    ).toContain('no mesmo lugar, com o mesmo item');
  });

  it('deixa o texto da etapa quando ele também serve à instância', () => {
    expect(
      incidentResolutionHelp({ kind: 'reassign', incident: EXPIRED_INSTANCE }),
    ).toBe(resolutionHelp({ kind: 'reassign', cause: CAUSE }));
  });

  it('usa o texto da etapa quando ela não se repete', () => {
    const incident = fakeIncident({ cause: CAUSE });

    expect(incidentResolutionHelp({ kind: 'skip', incident })).toBe(
      resolutionHelp({ kind: 'skip', cause: CAUSE }),
    );
  });
});
