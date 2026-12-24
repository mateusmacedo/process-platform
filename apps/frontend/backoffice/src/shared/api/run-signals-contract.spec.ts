import { toRun } from './run-contract-readers';
import { toSignalSubscription } from './run-signals-contract';

const LISTENING = {
  activationId: 'token-1',
  step: 'n-pay',
  stepName: 'Pagar fornecedor',
  signalName: 'parada.geral',
  exception: { id: 'x-stop', name: 'Parada geral', interrupting: true },
};

const RUN_BODY = {
  runId: 'run-1',
  cardId: 'c-1',
  boardId: 'b-1',
  processId: 'p-1',
  processVersion: 2,
  trigger: 'manual',
  lifecycle: 'active',
};

describe('toSignalSubscription', () => {
  it('lê a escuta de uma borda, com o nome dela e se interrompe a etapa', () => {
    expect(toSignalSubscription(LISTENING)).toEqual(LISTENING);
  });

  it('lê a escuta da própria etapa e a de qualquer sinal', () => {
    const own = { ...LISTENING, signalName: null, exception: null };

    expect(toSignalSubscription(own)).toEqual(own);
  });

  it('usa o endereço da etapa sem nome e deixa vazio o nome da borda sem nome', () => {
    const unnamed = {
      ...LISTENING,
      stepName: '',
      exception: { id: 'x-stop', name: null, interrupting: false },
    };

    expect(toSignalSubscription(unnamed)).toMatchObject({
      stepName: 'n-pay',
      exception: { id: 'x-stop', name: '', interrupting: false },
    });
  });

  it.each([
    ['que não é um objeto', 'parada.geral'],
    ['sem a ativação', { ...LISTENING, activationId: undefined }],
    ['sem o endereço da etapa', { ...LISTENING, step: '' }],
    ['sem o nome do sinal', { ...LISTENING, signalName: undefined }],
    ['sem dizer quem escuta', { ...LISTENING, exception: undefined }],
    [
      'com a borda sem id',
      { ...LISTENING, exception: { name: 'Parada', interrupting: true } },
    ],
    [
      'com a borda que não diz se interrompe',
      { ...LISTENING, exception: { id: 'x-stop', name: 'Parada geral' } },
    ],
  ])('recusa a escuta %s', (_, value) => {
    expect(toSignalSubscription(value)).toBeNull();
  });
});

describe('toRun: sinais escutados', () => {
  it('lê os sinais que a execução escuta, na ordem do serviço', () => {
    const own = { ...LISTENING, signalName: null, exception: null };
    const run = toRun({ ...RUN_BODY, signalSubscriptions: [own, LISTENING] });

    expect(run?.signalSubscriptions).toEqual([own, LISTENING]);
  });

  it('sem o campo, a execução não escuta sinal nenhum', () => {
    expect(toRun(RUN_BODY)?.signalSubscriptions).toEqual([]);
  });

  it('recusa a execução com uma escuta fora do contrato', () => {
    const broken = { ...LISTENING, signalName: undefined };

    expect(toRun({ ...RUN_BODY, signalSubscriptions: [broken] })).toBeNull();
  });
});
