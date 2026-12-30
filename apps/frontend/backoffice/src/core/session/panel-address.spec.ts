import {
  requestedWorkspaceOf,
  withWorkspace,
  writeWorkspaceAddress,
} from './panel-address';

describe('withWorkspace', () => {
  it.each([
    ['/quadro', '/quadro?espaco=w-2'],
    ['/quadro?quadro=b-1&card=CP-1', '/quadro?quadro=b-1&card=CP-1&espaco=w-2'],
    [
      '/processos?espaco=w-1&processo=p-1',
      '/processos?espaco=w-2&processo=p-1',
    ],
    ['/processos#passo', '/processos?espaco=w-2#passo'],
    ['/', '/?espaco=w-2'],
  ])('leva o espaço a %s', (href, expected) => {
    expect(withWorkspace(href, 'w-2')).toBe(expected);
  });

  it('sem espaço, devolve o endereço como veio', () => {
    expect(withWorkspace('/quadro?quadro=b-1', undefined)).toBe(
      '/quadro?quadro=b-1',
    );
  });

  it('codifica um id com caracteres do endereço', () => {
    const href = withWorkspace('/quadro', 'a&b=c');

    expect(requestedWorkspaceOf(href)).toBe('a&b=c');
    expect(href).toBe('/quadro?espaco=a%26b%3Dc');
  });
});

describe('requestedWorkspaceOf', () => {
  it.each([
    ['/quadro?espaco=w-1', 'w-1'],
    ['/quadro?quadro=b-1&espaco=w-2#x', 'w-2'],
    ['/quadro', null],
    ['/quadro?espaco=', null],
  ])('lê o espaço pedido por %s', (path, expected) => {
    expect(requestedWorkspaceOf(path)).toBe(expected);
  });
});

describe('writeWorkspaceAddress', () => {
  afterEach(() => window.history.replaceState(null, '', '/'));

  it('põe o espaço no endereço aberto sem criar entrada no histórico', () => {
    window.history.replaceState({ old: true }, '', '/quadro?quadro=b-1#c');
    const entries = window.history.length;

    writeWorkspaceAddress('w-2');

    const { pathname, search, hash } = window.location;
    expect(`${pathname}${search}${hash}`).toBe(
      '/quadro?quadro=b-1&espaco=w-2#c',
    );
    expect(window.history).toHaveLength(entries);
    expect(window.history.state).toBeNull();
  });
});
