import {
  FAKE_ACTIVITY_TITLE,
  fakeActivityActivation,
} from '@/shared/api/run-activity-fake';
import { fakeRun, fakeTimerActivation } from '@/shared/api/run-api-fake';

import type { DocumentStep } from '../viewer/document-steps';
import { runMarks } from './run-step-states';

const STEPS: readonly DocumentStep[] = [
  { stepRef: 'notify', label: 'Avisar o fornecedor', kind: 'task' },
  { stepRef: 'review', label: 'Analisar', kind: 'task' },
];

describe('runMarks: atividade automática', () => {
  it('marca a etapa como em curso e leva a atividade aos detalhes dela', () => {
    const run = fakeRun({
      activations: [fakeActivityActivation({ step: 'notify' })],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.states.get('notify')).toBe('active');
    expect(marks.details.get('notify')?.activityWaits).toEqual([
      { activationId: 'token-5', title: FAKE_ACTIVITY_TITLE },
    ]);
  });

  it('chama de "Atividade automática" a etapa que não traz o título', () => {
    const run = fakeRun({
      activations: [
        fakeActivityActivation({ step: 'notify', activityTitle: undefined }),
      ],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.details.get('notify')?.activityWaits).toEqual([
      { activationId: 'token-5', title: 'Atividade automática' },
    ]);
  });

  it('guarda uma atividade por ativação da mesma etapa', () => {
    const run = fakeRun({
      activations: [
        fakeActivityActivation({ step: 'notify' }),
        fakeActivityActivation({ step: 'notify', activationId: 'token-6' }),
      ],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(
      marks.details.get('notify')?.activityWaits?.map((w) => w.activationId),
    ).toEqual(['token-5', 'token-6']);
  });

  it('não leva atividade aos detalhes da etapa que espera outra coisa', () => {
    const run = fakeRun({
      activations: [fakeTimerActivation({ step: 'review' })],
    });

    const marks = runMarks({ run, timeline: [], steps: STEPS });

    expect(marks.details.get('review')?.activityWaits).toBeUndefined();
  });
});
