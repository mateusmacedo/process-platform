import type { Collaboration, Participant } from './collaboration';
import {
  addParticipant,
  changeOutline,
  changeParticipant,
  chooseProcess,
  flowsOf,
  flowsReleasedBy,
  OWN_PROCESS,
  otherWithoutOutline,
  removeParticipant,
  withPartner,
} from './collaboration-edits';
import { SHOP_COLLABORATION } from './collaboration-test-kit';
import { sequentialIds } from './test-graph';

const SELLING = { definitionId: 'process-7', name: 'Vender', version: 2 };

/** A colaboração em que o pedido chega a um bloco do processo do fornecedor. */
const TO_SELLING: Collaboration = {
  ...SHOP_COLLABORATION,
  participants: [
    SHOP_COLLABORATION.participants[0],
    { id: 'p-fornecedor', name: 'Fornecedor', processRef: SELLING },
  ],
  messageFlows: [
    {
      ...SHOP_COLLABORATION.messageFlows[0],
      targetRef: { participantRef: 'p-fornecedor', elementRef: 'inicio' },
    },
  ],
};

describe('addParticipant', () => {
  it('cria com o primeiro participante o do próprio processo, com o nome dele', () => {
    const created = addParticipant({
      collaboration: undefined,
      processName: 'Comprar',
      createId: sequentialIds('id'),
    });

    expect(created).toEqual({
      id: 'id-1',
      participants: [
        { id: 'id-2', name: 'Comprar', processRef: { self: true } },
        { id: 'id-3', name: 'Participante 1' },
      ],
      messageFlows: [],
    });
  });

  it('depois do primeiro, cria só o participante, com um nome que nenhum outro tem', () => {
    const named = changeParticipant({
      collaboration: SHOP_COLLABORATION,
      id: 'p-fornecedor',
      change: (current) => ({ ...current, name: 'Participante 1' }),
    });

    const { participants } = addParticipant({
      collaboration: named,
      processName: 'Comprar',
      createId: () => 'novo',
    });

    expect(participants).toHaveLength(3);
    expect(participants[2]).toEqual({ id: 'novo', name: 'Participante 2' });
  });
});

describe('contorno', () => {
  it('grava só o contorno que difere do padrão', () => {
    const outlined = changeOutline({
      collaboration: SHOP_COLLABORATION,
      participantId: 'p-loja',
      outlined: true,
    });
    const back = changeOutline({
      collaboration: outlined,
      participantId: 'p-loja',
      outlined: false,
    });

    expect(outlined.participants[0].outlined).toBe(true);
    expect(back.participants[0]).not.toHaveProperty('outlined');
  });

  it('acha o outro participante que já está sem contorno', () => {
    const params = { collaboration: SHOP_COLLABORATION };

    expect(
      otherWithoutOutline({ ...params, participantId: 'p-fornecedor' })?.id,
    ).toBe('p-loja');
    expect(
      otherWithoutOutline({ ...params, participantId: 'p-loja' }),
    ).toBeUndefined();
  });
});

describe('chooseProcess', () => {
  it('leva as pontas dos fluxos para a borda quando o processo sai ou é outro', () => {
    const choice = {
      collaboration: TO_SELLING,
      participantId: 'p-fornecedor',
      processRef: undefined,
    };

    const changed = chooseProcess(choice);

    expect(flowsReleasedBy(choice).map((flow) => flow.id)).toEqual([
      'mf-pedido',
    ]);
    expect(changed.participants[1].processRef).toBeUndefined();
    expect(changed.messageFlows[0]).toMatchObject({
      sourceRef: { participantRef: 'p-loja', elementRef: 'enviar' },
      targetRef: { participantRef: 'p-fornecedor' },
    });
    expect(changed.messageFlows[0].targetRef.elementRef).toBeUndefined();
    const other = { ...SELLING, definitionId: 'process-9' };
    expect(flowsReleasedBy({ ...choice, processRef: other })).toHaveLength(1);
  });

  it('mantém as pontas ao trocar só a versão do mesmo processo', () => {
    const choice = {
      collaboration: TO_SELLING,
      participantId: 'p-fornecedor',
      processRef: { ...SELLING, version: 3 },
    };

    const changed = chooseProcess(choice);

    expect(flowsReleasedBy(choice)).toEqual([]);
    expect(changed.participants[1].processRef).toEqual({
      ...SELLING,
      version: 3,
    });
    expect(changed.messageFlows).toEqual(TO_SELLING.messageFlows);
  });

  it('escolher de novo o próprio processo não solta as pontas dele', () => {
    const choice = {
      collaboration: SHOP_COLLABORATION,
      participantId: 'p-loja',
      processRef: OWN_PROCESS,
    };

    expect(flowsReleasedBy(choice)).toEqual([]);
    expect(chooseProcess(choice)).toEqual(SHOP_COLLABORATION);
  });

  it('dá contorno ao próprio processo quando outro Pool já está sem o dele', () => {
    const collaboration: Collaboration = {
      ...SHOP_COLLABORATION,
      participants: [{ id: 'a', outlined: false }, { id: 'b' }],
      messageFlows: [],
    };

    const changed = chooseProcess({
      collaboration,
      participantId: 'b',
      processRef: OWN_PROCESS,
    });

    expect(changed.participants[1]).toEqual({
      id: 'b',
      processRef: { self: true },
      outlined: true,
    });
  });
});

describe('withPartner', () => {
  const participant: Participant = { id: 'p', partnerEntityRefs: ['pe-1'] };

  it('marca empresas e papéis ao mesmo tempo, sem repetir', () => {
    const company = withPartner({
      participant,
      member: 'partnerEntityRefs',
      partnerId: 'pe-1',
      chosen: true,
    });
    const both = withPartner({
      participant: company,
      member: 'partnerRoleRefs',
      partnerId: 'pr-1',
      chosen: true,
    });

    expect(both).toEqual({
      id: 'p',
      partnerEntityRefs: ['pe-1'],
      partnerRoleRefs: ['pr-1'],
    });
  });

  it('tira do documento a lista que fica vazia', () => {
    const none = withPartner({
      participant,
      member: 'partnerEntityRefs',
      partnerId: 'pe-1',
      chosen: false,
    });

    expect(none.partnerEntityRefs).toBeUndefined();
  });
});

describe('removeParticipant', () => {
  it('tira o participante com os fluxos dele e deixa os outros', () => {
    const three = addParticipant({
      collaboration: SHOP_COLLABORATION,
      processName: 'Comprar',
      createId: () => 'p-novo',
    });

    const removed = removeParticipant(three, 'p-fornecedor');

    expect(flowsOf(three, 'p-loja')).toHaveLength(1);
    expect(flowsOf(three, 'p-novo')).toHaveLength(0);
    expect(removed.participants.map(({ id }) => id)).toEqual([
      'p-loja',
      'p-novo',
    ]);
    expect(removed.messageFlows).toEqual([]);
    expect(removeParticipant(three, 'p-novo').messageFlows).toHaveLength(1);
  });
});
