import { SHOP_COLLABORATION } from './collaboration-test-kit';
import {
  addMessageFlow,
  changeMessageFlow,
  inverted,
  removeMessageFlow,
  withFlowEnd,
} from './message-flow-edits';

const [ORDER] = SHOP_COLLABORATION.messageFlows;

describe('edição dos fluxos de mensagem', () => {
  it('cria o fluxo da borda do primeiro participante para a do segundo', () => {
    const { messageFlows } = addMessageFlow({
      collaboration: SHOP_COLLABORATION,
      id: 'novo',
    });

    expect(messageFlows).toHaveLength(2);
    expect(messageFlows[1]).toEqual({
      id: 'novo',
      name: 'Fluxo 1',
      sourceRef: { participantRef: 'p-loja' },
      targetRef: { participantRef: 'p-fornecedor' },
    });
  });

  it('não cria o fluxo sem dois participantes', () => {
    const alone = {
      ...SHOP_COLLABORATION,
      participants: SHOP_COLLABORATION.participants.slice(0, 1),
      messageFlows: [],
    };

    expect(addMessageFlow({ collaboration: alone, id: 'novo' })).toBe(alone);
  });

  it('não limita quantos fluxos chegam ao mesmo elemento', () => {
    let collaboration = SHOP_COLLABORATION;
    for (const id of ['a', 'b', 'c']) {
      collaboration = changeMessageFlow({
        collaboration: addMessageFlow({ collaboration, id }),
        id,
        change: (flow) => ({
          ...flow,
          sourceRef: { participantRef: 'p-fornecedor' },
          targetRef: { participantRef: 'p-loja', elementRef: 'inicio' },
        }),
      });
    }

    const arrivals = collaboration.messageFlows.filter(
      (flow) => flow.targetRef.elementRef === 'inicio',
    );
    expect(arrivals).toHaveLength(3);
  });

  it('troca uma ponta, inverte o sentido e remove', () => {
    const end = { participantRef: 'p-loja', elementRef: 'fim' };

    expect(
      withFlowEnd({ flow: ORDER, member: 'sourceRef', end }).sourceRef,
    ).toEqual(end);
    expect(inverted(ORDER)).toEqual({
      ...ORDER,
      sourceRef: ORDER.targetRef,
      targetRef: ORDER.sourceRef,
    });
    expect(
      removeMessageFlow(SHOP_COLLABORATION, 'mf-pedido').messageFlows,
    ).toEqual([]);
  });
});
