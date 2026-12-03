import {
  DATA_KEY_LIMIT,
  isDataKey,
  suggestDataKey,
  uniqueDataKey,
} from './data-keys';

describe('isDataKey', () => {
  it('aceita letras minúsculas, dígitos e sublinhado, começando por letra', () => {
    expect(isDataKey('valor')).toBe(true);
    expect(isDataKey('valor_do_pedido_2')).toBe(true);
  });

  it('recusa o que não serve de nome numa expressão', () => {
    const refused = [
      '',
      'Valor',
      '2valor',
      '_valor',
      'valor total',
      'valor-total',
      'ação',
    ];
    for (const key of refused) {
      expect(isDataKey(key)).toBe(false);
    }
    expect(isDataKey(12)).toBe(false);
    expect(isDataKey(undefined)).toBe(false);
  });

  it('recusa a palavra reservada da linguagem e a chave longa demais', () => {
    expect(isDataKey('in')).toBe(false);
    expect(isDataKey('true')).toBe(false);
    expect(isDataKey('a'.repeat(DATA_KEY_LIMIT))).toBe(true);
    expect(isDataKey('a'.repeat(DATA_KEY_LIMIT + 1))).toBe(false);
  });
});

describe('suggestDataKey', () => {
  it('tira acentos, põe em minúsculas e junta as palavras com sublinhado', () => {
    expect(suggestDataKey('Valor do pedido')).toBe('valor_do_pedido');
    expect(suggestDataKey('  Aprovação (diretoria)!  ')).toBe(
      'aprovacao_diretoria',
    );
  });

  it('põe um prefixo quando o nome não começa por letra', () => {
    expect(suggestDataKey('2 vias')).toBe('dado_2_vias');
  });

  it('usa a chave reserva quando o nome não tem nada aproveitável ou é palavra reservada', () => {
    expect(suggestDataKey('???')).toBe('dado');
    expect(suggestDataKey('')).toBe('dado');
    expect(suggestDataKey('In')).toBe('dado');
  });

  it('corta o nome longo no limite, sem terminar em sublinhado', () => {
    const key = suggestDataKey(`${'a'.repeat(DATA_KEY_LIMIT - 1)} b c`);

    expect(key).toBe('a'.repeat(DATA_KEY_LIMIT - 1));
    expect(isDataKey(key)).toBe(true);
  });

  it.each([
    ['__Valor__', 'valor'],
    ['valor___total', 'valor_total'],
    ['_2_vias_', 'dado_2_vias'],
    ['_', 'dado'],
    ['a', 'a'],
  ])('trata os sublinhados do nome %j como separadores', (label, key) => {
    expect(suggestDataKey(label)).toBe(key);
  });

  it('corta no limite depois de pôr o prefixo', () => {
    const key = suggestDataKey(`2${'b'.repeat(DATA_KEY_LIMIT)}`);

    expect(key).toBe(`dado_2${'b'.repeat(DATA_KEY_LIMIT - 6)}`);
  });

  it('lê em tempo linear um nome longo com muitos separadores seguidos', () => {
    const label = `Valor${' _-'.repeat(200_000)}total${'_'.repeat(200_000)}`;

    expect(suggestDataKey(label)).toBe('valor_total');
  });
});

describe('uniqueDataKey', () => {
  it('devolve a chave desejada quando ela está livre', () => {
    expect(uniqueDataKey({ base: 'valor', taken: new Set(['prazo']) })).toBe(
      'valor',
    );
  });

  it('acrescenta o primeiro número livre quando a chave já está em uso', () => {
    const taken = new Set(['valor', 'valor_2']);

    expect(uniqueDataKey({ base: 'valor', taken })).toBe('valor_3');
  });

  it('mantém o limite de tamanho ao acrescentar o número', () => {
    const base = 'a'.repeat(DATA_KEY_LIMIT);

    const key = uniqueDataKey({ base, taken: new Set([base]) });

    expect(key).toBe(`${'a'.repeat(DATA_KEY_LIMIT - 2)}_2`);
    expect(isDataKey(key)).toBe(true);
  });
});
