import {
  ANY_MEMBER,
  type TaskCandidate,
} from '@/shared/api/task-candidates-contract';

import {
  candidateOptionsOf,
  chosenCandidates,
  draftOf,
  isChosen,
  withToggled,
} from './task-candidates-draft';
import { directoryOf } from './workspace-directory';

const FISCAL: TaskCandidate = { kind: 'group', id: 'g-1' };
const BRUNO: TaskCandidate = { kind: 'person', id: 'p-2' };

function people(count: number): TaskCandidate[] {
  return Array.from({ length: count }, (_, index) => ({
    kind: 'person',
    id: `p-${index}`,
  }));
}

describe('draftOf', () => {
  it('começa pelos candidatos da tarefa, ou por qualquer membro sem nenhum marcado', () => {
    expect(draftOf([FISCAL, BRUNO])).toEqual({
      anyone: false,
      chosen: [FISCAL, BRUNO],
    });
    expect(draftOf([ANY_MEMBER])).toEqual({ anyone: true, chosen: [] });
  });
});

describe('chosenCandidates', () => {
  it('dá qualquer membro sozinho, mesmo com candidatos guardados', () => {
    expect(chosenCandidates({ anyone: true, chosen: [FISCAL] })).toEqual([
      ANY_MEMBER,
    ]);
  });

  it('dá a lista de 1 a 20 candidatos e recusa a vazia e a que passa do teto', () => {
    expect(chosenCandidates({ anyone: false, chosen: [BRUNO] })).toEqual([
      BRUNO,
    ]);
    expect(
      chosenCandidates({ anyone: false, chosen: people(20) }),
    ).toHaveLength(20);
    expect(chosenCandidates({ anyone: false, chosen: [] })).toBeNull();
    expect(chosenCandidates({ anyone: false, chosen: people(21) })).toBeNull();
  });
});

describe('withToggled', () => {
  it('marca o candidato no fim da lista e desmarca só o dele', () => {
    const both = withToggled({ chosen: [FISCAL], candidate: BRUNO });

    expect(both).toEqual([FISCAL, BRUNO]);
    expect(withToggled({ chosen: both, candidate: FISCAL })).toEqual([BRUNO]);
  });

  it('distingue o tipo quando o id é o mesmo', () => {
    const unit: TaskCandidate = { kind: 'unit', id: 'g-1' };
    const both = withToggled({ chosen: [FISCAL], candidate: unit });

    expect(isChosen({ chosen: [FISCAL], candidate: unit })).toBe(false);
    expect(withToggled({ chosen: both, candidate: unit })).toEqual([FISCAL]);
  });
});

describe('candidateOptionsOf', () => {
  const directory = directoryOf({
    groups: [
      { kind: 'group', id: 'g-2', name: 'Jurídico' },
      { kind: 'group', id: 'g-1', name: 'Fiscal' },
      { kind: 'unit', id: 'u-1', name: 'Filial Sul' },
    ],
    members: [{ personId: 'p-1', name: 'Ana' }],
  });

  it('oferece o que a lista do espaço tem do tipo, em ordem de nome, sem repetir o candidato da tarefa', () => {
    const options = candidateOptionsOf({
      directory,
      kind: 'group',
      current: [FISCAL, BRUNO],
    });

    expect(options.map((option) => option.name)).toEqual([
      'Fiscal',
      'Jurídico',
    ]);
  });

  it('mantém no fim o candidato da tarefa que a lista não traz', () => {
    const options = candidateOptionsOf({
      directory,
      kind: 'person',
      current: [BRUNO, ANY_MEMBER],
    });

    expect(options).toEqual([
      { id: 'p-1', name: 'Ana' },
      { id: 'p-2', name: 'Uma pessoa não encontrada no espaço' },
    ]);
  });
});
