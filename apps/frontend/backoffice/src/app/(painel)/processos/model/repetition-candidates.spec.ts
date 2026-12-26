import type { StepCandidate } from './blocks';
import {
  hasComputedCandidate,
  hasSharedCandidate,
} from './repetition-candidates';

const PERSON: StepCandidate = { kind: 'person', id: 'p-ana' };
const CARD_ASSIGNEE: StepCandidate = { kind: 'card-assignee' };
const GROUP: StepCandidate = { kind: 'group', id: 'g-1' };

describe('candidatos da etapa que se repete', () => {
  it.each<{ readonly name: string; readonly candidate: StepCandidate }>([
    {
      name: 'por expressão',
      candidate: { kind: 'person', expression: 'repeticao.item' },
    },
    {
      name: 'recortado pela unidade de uma pessoa',
      candidate: { kind: 'position', id: 'c-1', sameUnitAs: 'x' },
    },
  ])('conhece o candidato calculado: $name', ({ candidate }) => {
    expect(hasComputedCandidate([PERSON, candidate])).toBe(true);
  });

  it('aceita como fixos a pessoa, o grupo e o responsável do cartão', () => {
    expect(hasComputedCandidate([PERSON, GROUP, CARD_ASSIGNEE])).toBe(false);
    expect(hasComputedCandidate()).toBe(false);
  });

  it('conhece o candidato que é mais de uma pessoa', () => {
    expect(hasSharedCandidate([PERSON, GROUP])).toBe(true);
    expect(hasSharedCandidate([PERSON, CARD_ASSIGNEE])).toBe(false);
    expect(hasSharedCandidate()).toBe(false);
  });
});
