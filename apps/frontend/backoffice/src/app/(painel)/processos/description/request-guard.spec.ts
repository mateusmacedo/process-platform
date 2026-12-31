import {
  type GuardedRequest,
  type GuardOwner,
  readRequestGuard,
  removeRequestGuard,
  writeRequestGuard,
} from './request-guard';

const OWNER: GuardOwner = {
  workspaceId: 'w-1',
  processId: 'proc-1',
  personId: 'p-ana',
};

const REQUEST: GuardedRequest = {
  idempotencyKey: 'chave',
  processId: 'proc-1',
  draftRevision: 3,
  levelPath: [],
  unsaved: false,
};

function blockStorage() {
  const refuse = () => {
    throw new DOMException('bloqueado', 'SecurityError');
  };
  vi.spyOn(Storage.prototype, 'getItem').mockImplementation(refuse);
  vi.spyOn(Storage.prototype, 'setItem').mockImplementation(refuse);
  vi.spyOn(Storage.prototype, 'removeItem').mockImplementation(refuse);
}

afterEach(() => {
  vi.restoreAllMocks();
  window.sessionStorage.clear();
});

describe('guarda do pedido de descrição', () => {
  it('devolve o que gravou', () => {
    writeRequestGuard({ owner: OWNER, request: REQUEST });

    expect(readRequestGuard(OWNER)).toEqual(REQUEST);
  });

  it('não lança com o armazenamento bloqueado, e não devolve nada', () => {
    blockStorage();

    expect(() =>
      writeRequestGuard({ owner: OWNER, request: REQUEST }),
    ).not.toThrow();
    expect(readRequestGuard(OWNER)).toBeNull();
    expect(() => removeRequestGuard(OWNER)).not.toThrow();
  });

  it('não devolve nada de um conteúdo estragado', () => {
    writeRequestGuard({ owner: OWNER, request: REQUEST });
    const key = window.sessionStorage.key(0) as string;
    window.sessionStorage.setItem(key, '{estragado');

    expect(readRequestGuard(OWNER)).toBeNull();
  });

  it('não guarda, não lê e não apaga sem o id da pessoa', () => {
    const anonymous = { ...OWNER, personId: undefined };
    writeRequestGuard({ owner: OWNER, request: REQUEST });
    const removing = vi.spyOn(Storage.prototype, 'removeItem');
    const reading = vi.spyOn(Storage.prototype, 'getItem');
    const writing = vi.spyOn(Storage.prototype, 'setItem');

    writeRequestGuard({ owner: anonymous, request: REQUEST });
    const read = readRequestGuard(anonymous);
    removeRequestGuard(anonymous);

    expect(read).toBeNull();
    expect(writing).not.toHaveBeenCalled();
    expect(reading).not.toHaveBeenCalled();
    expect(removing).not.toHaveBeenCalled();
  });

  it.each<[string, Partial<GuardOwner>]>([
    ['outro espaço', { workspaceId: 'w-2' }],
    ['outro processo', { processId: 'proc-2' }],
    ['outra pessoa', { personId: 'p-bruno' }],
  ])('tem uma guarda própria para %s', (_name, change) => {
    const other = { ...OWNER, ...change };
    writeRequestGuard({ owner: OWNER, request: REQUEST });
    const before = readRequestGuard(other);
    writeRequestGuard({
      owner: other,
      request: { ...REQUEST, idempotencyKey: 'outra' },
    });
    removeRequestGuard(other);

    expect(before).toBeNull();
    expect(readRequestGuard(OWNER)).toEqual(REQUEST);
  });
});
