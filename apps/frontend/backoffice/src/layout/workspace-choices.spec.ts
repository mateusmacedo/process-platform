import type { WorkspaceAccess } from '@/core/session/session';

import { workspaceChoices } from './workspace-choices';

function workspace(id: string, name: string): WorkspaceAccess {
  return { id, name, permissions: [] };
}

const WORKSPACES = [
  workspace('w-v', 'Vendas'),
  workspace('w-j', 'Jurídico'),
  workspace('w-a', 'Águas'),
  workspace('w-p', 'Pessoas'),
];

interface Search {
  readonly query?: string;
  readonly recentIds?: readonly string[];
}

function namesOf({ query = '', recentIds = [] }: Search): readonly string[] {
  return workspaceChoices({ workspaces: WORKSPACES, recentIds, query }).map(
    (choice) => choice.name,
  );
}

describe('workspaceChoices', () => {
  it('sem busca nem últimos usados, ordena pelo nome, com o acento no lugar certo', () => {
    expect(namesOf({})).toEqual(['Águas', 'Jurídico', 'Pessoas', 'Vendas']);
  });

  it('mostra primeiro os últimos usados, na ordem de uso, ignorando o que saiu', () => {
    expect(namesOf({ recentIds: ['w-x', 'w-v', 'w-p'] })).toEqual([
      'Vendas',
      'Pessoas',
      'Águas',
      'Jurídico',
    ]);
  });

  it.each([
    ['juridico', ['Jurídico']],
    ['JURÍ', ['Jurídico']],
    ['agu', ['Águas']],
    ['as', ['Águas', 'Pessoas', 'Vendas']],
    ['zzz', []],
  ])('encontra "%s" sem distinguir acento nem caixa', (query, expected) => {
    expect(namesOf({ query })).toEqual(expected);
  });

  it('não muda a ordem da lista recebida', () => {
    namesOf({});

    expect(WORKSPACES.map((choice) => choice.id)).toEqual([
      'w-v',
      'w-j',
      'w-a',
      'w-p',
    ]);
  });
});
