import type { StepInstance } from '@/shared/process/step-instance';

import { withInstances } from './step-instances';
import type { StepDetails } from './viewer/step-details';

const FIRST: StepInstance = { mode: 'parallel', number: 1, total: 2 };
const SECOND: StepInstance = { mode: 'parallel', number: 2, total: 2 };

function detailsOf(stepRef: string): StepDetails {
  return { stepRef, name: stepRef, entries: [], events: [] };
}

describe('withInstances', () => {
  it('junta as instâncias abertas na etapa delas e deixa as outras etapas como estavam', () => {
    const other = detailsOf('revisar');
    const details = new Map([
      ['cotar', detailsOf('cotar')],
      ['revisar', other],
    ]);

    const completed = withInstances({
      details,
      open: [
        { step: 'cotar', repetition: FIRST },
        { step: 'cotar', repetition: SECOND },
        { step: 'revisar' },
      ],
    });

    expect(completed.get('cotar')?.instances).toEqual([FIRST, SECOND]);
    expect(completed.get('revisar')).toBe(other);
  });

  it('não cria etapa que os detalhes não têm', () => {
    const completed = withInstances({
      details: new Map(),
      open: [{ step: 'cotar', repetition: FIRST }],
    });

    expect(completed.size).toBe(0);
  });
});
