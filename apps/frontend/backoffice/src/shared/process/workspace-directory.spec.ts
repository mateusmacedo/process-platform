import { directoryOf } from './workspace-directory';

describe('directoryOf', () => {
  it('lê as pessoas, os papéis e os agrupamentos com o nome da tela, em ordem de nome', () => {
    const directory = directoryOf({
      roles: [
        { id: 'r-2', name: 'Financeiro' },
        { id: 'r-1', name: 'Diretoria' },
      ],
      groups: [
        { kind: 'unit', id: 'u-1', name: 'Filial Sul' },
        { kind: 'group', id: 'g-1', name: 'Água e esgoto' },
        { kind: 'position', id: 'c-1', name: 'Gerente' },
      ],
      members: [
        { personId: 'p-2', name: '', email: 'bruno@exemplo.com' },
        { personId: 'p-1', name: 'Ana' },
      ],
    });

    expect(directory).toEqual({
      roles: [
        { id: 'r-1', name: 'Diretoria' },
        { id: 'r-2', name: 'Financeiro' },
      ],
      groups: [
        { kind: 'group', id: 'g-1', name: 'Água e esgoto' },
        { kind: 'unit', id: 'u-1', name: 'Filial Sul' },
        { kind: 'position', id: 'c-1', name: 'Gerente' },
      ],
      people: [
        { id: 'p-1', name: 'Ana' },
        { id: 'p-2', name: 'bruno@exemplo.com' },
      ],
    });
  });

  it('fica sem papéis e sem agrupamentos quando a leitura não os traz', () => {
    expect(directoryOf({ members: [] })).toEqual({
      roles: [],
      groups: [],
      people: [],
    });
  });
});
