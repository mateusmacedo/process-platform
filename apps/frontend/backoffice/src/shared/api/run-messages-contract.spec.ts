import { toRun } from './run-contract-readers';
import {
  toMessageReceipt,
  toMessageSubscription,
} from './run-messages-contract';

const ON_BOUNDARY = {
  activationId: 'token-1',
  step: 'n-pay',
  stepName: 'Pagar fornecedor',
  messageName: 'pedido.cancelado',
  exception: { id: 'x-stop', name: 'Cancelado', interrupting: true },
};
const OWN = { ...ON_BOUNDARY, exception: null };

const RUN_BODY = {
  runId: 'run-1',
  cardId: 'c-1',
  boardId: 'b-1',
  processId: 'p-1',
  processVersion: 2,
  trigger: 'manual',
  lifecycle: 'active',
};

describe('toMessageSubscription', () => {
  it('lê a espera da própria etapa e a de uma borda', () => {
    expect(toMessageSubscription(OWN)).toEqual(OWN);
    expect(toMessageSubscription(ON_BOUNDARY)).toEqual(ON_BOUNDARY);
  });

  it('usa o endereço da etapa sem nome', () => {
    expect(toMessageSubscription({ ...OWN, stepName: null })).toMatchObject({
      stepName: 'n-pay',
    });
  });

  it.each([
    ['que não é um objeto', 'pedido.cancelado'],
    ['sem a ativação', { ...OWN, activationId: '' }],
    ['sem o endereço da etapa', { ...OWN, step: undefined }],
    ['sem o nome da mensagem', { ...OWN, messageName: null }],
    ['sem dizer quem espera', { ...OWN, exception: undefined }],
    ['com a borda sem id', { ...OWN, exception: { interrupting: true } }],
  ])('recusa a espera %s', (_, value) => {
    expect(toMessageSubscription(value)).toBeNull();
  });
});

describe('toMessageReceipt', () => {
  const receipt = {
    activationId: 'token-1',
    messageName: 'pedido.recebido',
    receivedAt: '2026-12-10T12:00:00Z',
  };

  it('lê o recibo, com o instante vazio quando ele falta', () => {
    expect(toMessageReceipt(receipt)).toEqual(receipt);
    expect(toMessageReceipt({ ...receipt, receivedAt: null })).toEqual({
      ...receipt,
      receivedAt: '',
    });
  });

  it.each([
    ['que não é um objeto', null],
    ['sem a ativação', { ...receipt, activationId: undefined }],
    ['sem a mensagem', { ...receipt, messageName: '' }],
  ])('recusa o recibo %s', (_, value) => {
    expect(toMessageReceipt(value)).toBeNull();
  });
});

describe('toRun: mensagens esperadas', () => {
  it('lê a etapa que espera uma mensagem, com o prazo, e cada espera', () => {
    const run = toRun({
      ...RUN_BODY,
      activations: [
        {
          activationId: 'token-1',
          step: 'n-pay',
          waiting: 'message',
          dueAt: '2026-12-12T09:00:00.000Z',
        },
      ],
      messageSubscriptions: [OWN, ON_BOUNDARY],
    });

    expect(run?.activations[0]).toMatchObject({
      waiting: 'message',
      dueAt: '2026-12-12T09:00:00.000Z',
    });
    expect(run?.messageSubscriptions).toEqual([OWN, ON_BOUNDARY]);
  });

  it('sem o campo, a execução não espera mensagem nenhuma', () => {
    expect(toRun(RUN_BODY)?.messageSubscriptions).toEqual([]);
  });

  it('recusa a execução com uma espera fora do contrato', () => {
    const broken = { ...OWN, messageName: undefined };

    expect(toRun({ ...RUN_BODY, messageSubscriptions: [broken] })).toBeNull();
  });
});
