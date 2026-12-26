import type {
  DeclaredEventDefinition,
  EventDefinition,
  TimerEventDefinition,
} from './declarations';
import {
  EVENT_DECLARATIONS,
  ORDER_ITEM,
  SAMPLE_DECLARATIONS,
} from './declarations-test-kit';
import {
  declarationCode,
  declarationOf,
  definitionName,
  definitionRef,
  definitionsSummary,
  isDeclared,
  reusableDefinitionLabel,
  structureOf,
  triggerWords,
  uniformType,
  withDefinitionRef,
} from './event-types';

const TIMER: TimerEventDefinition = {
  id: 'd-t',
  type: 'timer',
  timeDuration: 'P2D',
};
const ESCALATION: DeclaredEventDefinition = {
  id: 'd-x',
  type: 'escalation',
  escalationRef: 'x-atraso',
};
const SIGNAL: DeclaredEventDefinition = {
  id: 'd-s',
  type: 'signal',
  signalRef: 's-pago',
};

const MESSAGE: DeclaredEventDefinition = {
  id: 'd-m',
  type: 'message',
  messageRef: 'm-pedido',
};

describe('referência e declaração da definição', () => {
  it.each([
    [ESCALATION, 'x-atraso', 'ATRASO'],
    [SIGNAL, 's-pago', undefined],
    [MESSAGE, 'm-pedido', undefined],
  ])('acha a declaração do tipo', (definition, ref, code) => {
    const declaration = declarationOf(definition, EVENT_DECLARATIONS);

    expect(definitionRef(definition)).toBe(ref);
    expect(declaration?.id).toBe(ref);
    expect(structureOf(definition, EVENT_DECLARATIONS)).toBe(ORDER_ITEM);
    expect(declaration && declarationCode(declaration, definition.type)).toBe(
      code,
    );
  });

  it('não tem estrutura sem referência', () => {
    const open: EventDefinition = { id: 'd', type: 'error' };

    expect(structureOf(open, EVENT_DECLARATIONS)).toBeUndefined();
  });

  it('troca e apaga a referência do tipo', () => {
    expect(withDefinitionRef(SIGNAL, 's-outro')).toEqual({
      id: 'd-s',
      type: 'signal',
      signalRef: 's-outro',
    });
    expect(withDefinitionRef(ESCALATION, undefined)).toEqual({
      id: 'd-x',
      type: 'escalation',
    });
  });
});

describe('definição de tempo', () => {
  it('não refere declaração nem tem estrutura', () => {
    expect(definitionRef(TIMER)).toBeUndefined();
    expect(declarationOf(TIMER, EVENT_DECLARATIONS)).toBeUndefined();
    expect(structureOf(TIMER, EVENT_DECLARATIONS)).toBeUndefined();
    expect(withDefinitionRef(TIMER, 's-pago')).toEqual(TIMER);
  });

  it('tem as palavras e o nome próprios', () => {
    expect(triggerWords('timer')).toMatchObject({
      title: 'Tempo',
      addButton: 'Adicionar tempo',
    });
    expect(triggerWords('signal').title).toBe('Sinal');
    expect(definitionName(TIMER, EVENT_DECLARATIONS)).toBe('após 2 dias');
    expect(uniformType([TIMER])).toBe('timer');
    expect(
      definitionsSummary(
        { eventDefinitions: [TIMER, SIGNAL] },
        EVENT_DECLARATIONS,
      ),
    ).toBe('Sinal: pedido-pago; Tempo: após 2 dias');
  });
});

describe('término', () => {
  const TERMINATE: EventDefinition = { id: 'd-t', type: 'terminate' };

  it('não refere declaração nem tem estrutura', () => {
    expect(isDeclared(TERMINATE)).toBe(false);
    expect(isDeclared(SIGNAL)).toBe(true);
    expect(definitionRef(TERMINATE)).toBeUndefined();
    expect(declarationOf(TERMINATE, EVENT_DECLARATIONS)).toBeUndefined();
    expect(structureOf(TERMINATE, EVENT_DECLARATIONS)).toBeUndefined();
    expect(withDefinitionRef(TERMINATE, 's-pago')).toEqual(TERMINATE);
  });

  it('tem as palavras e o nome próprios, e vem por último no resumo', () => {
    expect(triggerWords('terminate')).toMatchObject({
      title: 'Término',
      noun: 'término',
      addButton: 'Encerrar tudo',
    });
    expect(
      definitionsSummary(
        { eventDefinitions: [TERMINATE, SIGNAL] },
        EVENT_DECLARATIONS,
      ),
    ).toBe('Sinal: pedido-pago; Término: encerra tudo');
  });
});

describe('nomes para a tela', () => {
  it('nomeia o que falta, o sem nome e o sem referência', () => {
    const declarations = {
      ...SAMPLE_DECLARATIONS,
      signals: [{ id: 's-vazio', name: '  ' }],
    };

    expect(
      definitionName(
        { id: 'd', type: 'signal', signalRef: 's-vazio' },
        declarations,
      ),
    ).toBe('sinal sem nome');
    expect(definitionName(SIGNAL, declarations)).toBe('sinal que não existe');
    expect(definitionName({ id: 'd', type: 'escalation' }, declarations)).toBe(
      'qualquer escalação',
    );
  });

  it('diz que falta escolher a mensagem, que não tem captura de qualquer uma', () => {
    expect(
      definitionName({ id: 'd', type: 'message' }, EVENT_DECLARATIONS),
    ).toBe('mensagem não escolhida');
    expect(definitionName(MESSAGE, SAMPLE_DECLARATIONS)).toBe(
      'mensagem que não existe',
    );
  });

  it('resume um trecho por tipo', () => {
    const carrier = {
      eventDefinitions: [SIGNAL, { id: 'd', type: 'error' as const }],
      eventDefinitionRefs: ['r-atraso'],
    };

    expect(definitionsSummary(carrier, EVENT_DECLARATIONS)).toBe(
      'Erro: qualquer erro; Escalação: Atraso; Sinal: pedido-pago',
    );
  });

  it('diz o tipo só quando todas o têm', () => {
    expect(uniformType([])).toBeUndefined();
    expect(uniformType([SIGNAL, SIGNAL])).toBe('signal');
    expect(uniformType([SIGNAL, ESCALATION])).toBeUndefined();
  });

  it('rotula a definição reutilizável pela posição e pelo que ela pega', () => {
    expect(
      reusableDefinitionLabel({
        declarations: EVENT_DECLARATIONS,
        definitionId: 'r-pago',
      }),
    ).toBe('Definição reutilizável 3: pedido-pago');
    expect(
      reusableDefinitionLabel({
        declarations: EVENT_DECLARATIONS,
        definitionId: 'r-9',
      }),
    ).toBe('Definição que não existe');
  });
});
