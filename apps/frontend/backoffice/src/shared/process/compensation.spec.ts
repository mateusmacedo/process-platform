import { fakeRun } from '@/shared/api/run-api-fake';
import { fakePending } from '@/shared/api/run-api-fake-rules';
import { fakeCompensationActivation } from '@/shared/api/run-compensation-fake';
import type { RunActivation } from '@/shared/api/run-contract';

import {
  compensationActivations,
  compensationName,
  compensationTarget,
  decisionBlocked,
  isCompensation,
} from './compensation';

const PERSON: RunActivation = {
  activationId: 'token-1',
  taskId: 'run-1.a-1',
  step: 'step-1',
  stepName: 'Revisar contrato',
  waiting: 'person',
  milestone: null,
};

describe('compensation', () => {
  it('reconhece a ativação que desfaz uma etapa concluída', () => {
    const run = fakeRun({
      activations: [PERSON, fakeCompensationActivation()],
    });

    expect(isCompensation(PERSON)).toBe(false);
    expect(isCompensation(fakeCompensationActivation())).toBe(true);
    expect(compensationActivations(run)).toEqual([
      fakeCompensationActivation(),
    ]);
  });

  it('diz o nome "Desfazer: <etapa>" com o nome da tarefa de compensação ou com o da etapa original', () => {
    const named = fakeCompensationActivation({
      stepName: 'Desfazer: Aprovar',
    });
    const original = fakeCompensationActivation({ stepName: 'Aprovar' });

    expect(compensationName(named)).toBe('Desfazer: Aprovar');
    expect(compensationName(original)).toBe('Desfazer: Aprovar');
    expect(compensationTarget(named)).toBe('Aprovar');
    expect(compensationTarget(original)).toBe('Aprovar');
  });

  describe('decisionBlocked', () => {
    it('trava a decisão das etapas comuns fora do andamento normal, como antes', () => {
      expect(decisionBlocked(fakeRun(), PERSON)).toBe(false);
      expect(decisionBlocked(fakeRun({ lifecycle: 'paused' }), PERSON)).toBe(
        true,
      );
      expect(
        decisionBlocked(fakeRun({ lifecycle: 'cancelling' }), PERSON),
      ).toBe(true);
      expect(
        decisionBlocked(fakeRun({ pending: fakePending('pause') }), PERSON),
      ).toBe(true);
    });

    it('libera a compensação só com a execução em cancelamento, mesmo com o pedido pendente', () => {
      const compensation = fakeCompensationActivation();
      const cancelling = fakeRun({
        lifecycle: 'cancelling',
        pending: fakePending('cancel'),
      });

      expect(decisionBlocked(cancelling, compensation)).toBe(false);
      expect(decisionBlocked(fakeRun(), compensation)).toBe(true);
      expect(
        decisionBlocked(fakeRun({ lifecycle: 'paused' }), compensation),
      ).toBe(true);
    });
  });
});
