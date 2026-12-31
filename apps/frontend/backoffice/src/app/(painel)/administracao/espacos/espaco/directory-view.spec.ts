import type { WorkspaceGroup } from '@/shared/api/access-contract';

import {
  DIRECTORY_DETAILS,
  SOUTH_UNIT,
  TAX_GROUP,
} from '../../access-test-kit';
import {
  deletedText,
  groupPeopleText,
  groupsOfKind,
  membersByName,
  noneText,
  savedText,
  toThisText,
  withArticle,
} from './directory-view';

const MANAGER_POSITION: WorkspaceGroup = {
  id: 'c-manager',
  kind: 'position',
  name: 'Gerente',
  members: [],
  revision: 1,
};

describe('diretório do espaço: textos por tipo', () => {
  it.each([
    ['group', 'o grupo', 'a este grupo', 'Nenhum grupo.'],
    ['position', 'o cargo', 'a este cargo', 'Nenhum cargo.'],
    ['unit', 'a unidade', 'a esta unidade', 'Nenhuma unidade.'],
  ] as const)('concorda com o tipo %s', (kind, article, toThis, none) => {
    expect(withArticle(kind)).toBe(article);
    expect(toThisText(kind)).toBe(toThis);
    expect(noneText(kind)).toBe(none);
  });

  it.each([
    [TAX_GROUP, 'Grupo "Fiscal" salvo.', 'Grupo "Fiscal" excluído.'],
    [MANAGER_POSITION, 'Cargo "Gerente" salvo.', 'Cargo "Gerente" excluído.'],
    [SOUTH_UNIT, 'Unidade "Sul" salva.', 'Unidade "Sul" excluída.'],
  ])('diz o que foi salvo e excluído', (group, saved, deleted) => {
    expect(savedText(group)).toBe(saved);
    expect(deletedText(group)).toBe(deleted);
  });
});

describe('diretório do espaço: listas', () => {
  it('separa os agrupamentos por tipo, em ordem de nome', () => {
    const namesOf = (kind: 'group' | 'position' | 'unit') =>
      groupsOfKind({ workspace: DIRECTORY_DETAILS, kind }).map(
        (group) => group.name,
      );

    expect(namesOf('group')).toEqual(['Compras', 'Fiscal']);
    expect(namesOf('position')).toEqual([]);
    expect(namesOf('unit')).toEqual(['Sul']);
  });

  it('põe os membros em ordem de nome de tela', () => {
    const reversed = [...DIRECTORY_DETAILS.members].reverse();

    expect(membersByName(reversed).map((member) => member.personId)).toEqual([
      'p-ana',
      'p-bia',
    ]);
  });

  it.each([
    [['p-bia', 'p-ana'], '2 pessoas: Ana, bia@example.com'],
    [['p-ana'], '1 pessoa: Ana'],
    [[], 'Ninguém ainda.'],
    [['p-saiu'], 'Ninguém ainda.'],
  ])('conta e nomeia as pessoas de %j', (members, text) => {
    const group = { ...TAX_GROUP, members };

    expect(groupPeopleText({ workspace: DIRECTORY_DETAILS, group })).toBe(text);
  });
});
