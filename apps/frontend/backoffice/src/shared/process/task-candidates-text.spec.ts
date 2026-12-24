import {
  ANY_MEMBER,
  type TaskCandidate,
} from '@/shared/api/task-candidates-contract';

import { candidatesText, candidateText } from './task-candidates-text';
import { directoryOf } from './workspace-directory';

const VIEWER = { personId: 'p-1' };

const DIRECTORY = directoryOf({
  roles: [{ id: 'r-dir', name: 'Diretoria' }],
  groups: [
    { kind: 'group', id: 'g-1', name: 'Fiscal' },
    { kind: 'position', id: 'g-2', name: 'Gerente' },
    { kind: 'unit', id: 'g-3', name: 'Filial Sul' },
  ],
  members: [
    { personId: 'p-1', name: 'Ana' },
    { personId: 'p-2', name: '', email: 'bruno@exemplo.com' },
  ],
});

function textOf(candidate: TaskCandidate, directory = DIRECTORY): string {
  return candidateText({ candidate, directory, viewer: VIEWER });
}

describe('candidateText', () => {
  it.each<[string, TaskCandidate]>([
    ['Qualquer membro', ANY_MEMBER],
    ['Você', { kind: 'person', id: 'p-1' }],
    ['bruno@exemplo.com', { kind: 'person', id: 'p-2' }],
    ['Papel Diretoria', { kind: 'role', id: 'r-dir' }],
    ['Grupo Fiscal', { kind: 'group', id: 'g-1' }],
    ['Cargo Gerente', { kind: 'position', id: 'g-2' }],
    ['Unidade Filial Sul', { kind: 'unit', id: 'g-3' }],
  ])('mostra "%s" pela lista do espaço', (text, candidate) => {
    expect(textOf(candidate)).toBe(text);
  });

  it.each<[TaskCandidate['kind'], string, string]>([
    ['person', 'Uma pessoa do espaço', 'Uma pessoa não encontrada no espaço'],
    ['role', 'Um papel do espaço', 'Um papel não encontrado no espaço'],
    ['group', 'Um grupo do espaço', 'Um grupo não encontrado no espaço'],
    ['position', 'Um cargo do espaço', 'Um cargo não encontrado no espaço'],
    ['unit', 'Uma unidade do espaço', 'Uma unidade não encontrada no espaço'],
  ])(
    'sem o nome de %s, distingue a lista que não foi lida da que não o traz',
    (kind, unread, missing) => {
      const candidate = { kind, id: 'x-9' };

      expect(
        candidateText({ candidate, directory: null, viewer: VIEWER }),
      ).toBe(unread);
      expect(textOf(candidate)).toBe(missing);
    },
  );

  it('não troca o agrupamento pelo de outro tipo com o mesmo id', () => {
    expect(textOf({ kind: 'unit', id: 'g-1' })).toBe(
      'Uma unidade não encontrada no espaço',
    );
  });

  it('sem o id da pessoa na sessão, mostra a pessoa pelo nome', () => {
    expect(
      candidateText({
        candidate: { kind: 'person', id: 'p-1' },
        directory: DIRECTORY,
        viewer: {},
      }),
    ).toBe('Ana');
  });
});

describe('candidatesText', () => {
  it('separa os candidatos por vírgula, na ordem do serviço', () => {
    const candidates: TaskCandidate[] = [
      { kind: 'group', id: 'g-1' },
      { kind: 'person', id: 'p-1' },
      { kind: 'role', id: 'r-dir' },
    ];

    expect(
      candidatesText({ candidates, directory: DIRECTORY, viewer: VIEWER }),
    ).toBe('Grupo Fiscal, Você, Papel Diretoria');
  });

  it('diz que a tarefa está sem candidato', () => {
    expect(
      candidatesText({ candidates: [], directory: DIRECTORY, viewer: VIEWER }),
    ).toBe('Sem candidato');
  });
});
