import {
  displayNameOf,
  listOf,
  toMember,
  toPeoplePage,
  toPerson,
  toRole,
  toWorkspaceDetails,
  toWorkspaceSummary,
  toWorkspacesPage,
} from './access-contract';

describe('contrato do access', () => {
  it.each([
    ['sem id', { name: 'X', permissions: [] }],
    ['com nome que não é texto', { id: 'w', name: 1, permissions: [] }],
    ['sem lista de permissões', { id: 'w', name: 'X' }],
    ['com permissão que não é texto', { id: 'w', name: 'X', permissions: [1] }],
    ['que não é objeto', 'w'],
  ])('recusa o espaço %s', (_caso, value) => {
    expect(toWorkspaceSummary(value)).toBeNull();
    expect(toRole(value)).toBeNull();
  });

  it('lê o membro sem nome nem e-mail como textos vazios', () => {
    expect(toMember({ personId: 'p-1', roles: ['r-1'] })).toEqual({
      personId: 'p-1',
      name: '',
      email: '',
      roles: ['r-1'],
      status: 'active',
    });
  });

  it('lê o estado do membro, e vale como ativo quando o estado falta ou é desconhecido', () => {
    const pending = { personId: 'p-1', roles: ['r-1'], status: 'pending' };

    expect(toMember(pending)?.status).toBe('pending');
    expect(toMember({ ...pending, status: 'active' })?.status).toBe('active');
    expect(toMember({ ...pending, status: 'outro' })?.status).toBe('active');
  });

  it.each([
    ['sem personId', { roles: [] }],
    ['sem papéis', { personId: 'p-1' }],
  ])('recusa o membro %s', (_caso, value) => {
    expect(toMember(value)).toBeNull();
  });

  it('lê a pessoa e recusa a que não tem id', () => {
    expect(toPerson({ id: 'p-1' })).toEqual({
      id: 'p-1',
      name: '',
      email: '',
      active: true,
    });
    expect(toPerson({ name: 'Ana' })).toBeNull();
  });

  it.each([
    ['inativa', false, false],
    ['ativa', true, true],
    ['sem o campo, como as versões antigas do access', undefined, true],
  ])('lê a pessoa %s', (_caso, active, expected) => {
    expect(toPerson({ id: 'p-1', active })?.active).toBe(expected);
  });

  it('recusa a lista inteira quando um item sai do formato', () => {
    expect(listOf([{ id: 'p-1' }, {}], toPerson)).toBeNull();
    expect(listOf('não é lista', toPerson)).toBeNull();
  });

  it.each([
    ['com papel fora do formato', { roles: [{}], members: [] }],
    ['com membro fora do formato', { roles: [], members: [{}] }],
  ])('recusa os detalhes do espaço %s', (_caso, extra) => {
    expect(
      toWorkspaceDetails({ id: 'w', name: 'X', permissions: [], ...extra }),
    ).toBeNull();
  });

  it('recusa os detalhes que não são de um espaço', () => {
    expect(toWorkspaceDetails({})).toBeNull();
  });

  it('recusa a página de pessoas fora do formato', () => {
    expect(toPeoplePage('x')).toBeNull();
    expect(toPeoplePage({ items: [{}] })).toBeNull();
  });

  it('lê a página de espaços com o cursor da próxima', () => {
    const legal = { id: 'w-1', name: 'Jurídico', permissions: ['boards:read'] };

    expect(toWorkspacesPage({ items: [legal], nextCursor: 'c-2' })).toEqual({
      items: [legal],
      nextCursor: 'c-2',
    });
    expect(toWorkspacesPage({ items: [] })).toEqual({
      items: [],
      nextCursor: null,
    });
  });

  it.each([
    ['que não é objeto', [{ id: 'w-1', name: 'X', permissions: [] }]],
    ['sem lista de itens', { nextCursor: 'c-2' }],
    ['com espaço fora do formato', { items: [{ id: 'w-1' }] }],
  ])('recusa a página de espaços %s', (_caso, value) => {
    expect(toWorkspacesPage(value)).toBeNull();
  });

  it('mostra o nome, o e-mail ou um texto padrão', () => {
    expect(displayNameOf({ name: 'Ana', email: 'ana@example.com' })).toBe(
      'Ana',
    );
    expect(displayNameOf({ name: '', email: 'ana@example.com' })).toBe(
      'ana@example.com',
    );
    expect(displayNameOf({ name: '', email: '' })).toBe('Pessoa sem nome');
  });
});
