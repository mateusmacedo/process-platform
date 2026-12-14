import { changesOrigin, originOf } from './connection-origin';

describe('originOf', () => {
  it('junta esquema, servidor em minúsculas e porta, sem a porta que é a padrão do esquema', () => {
    expect(originOf('https://API.Exemplo.com/pedidos?x=1')).toBe(
      'https://api.exemplo.com',
    );
    expect(originOf(' http://api.exemplo.com:80 ')).toBe(
      'http://api.exemplo.com',
    );
    expect(originOf('https://api.exemplo.com:8443')).toBe(
      'https://api.exemplo.com:8443',
    );
  });

  it('escreve do mesmo jeito a porta padrão dita e a omitida', () => {
    expect(originOf('https://api.exemplo.com:443/v2')).toBe(
      originOf('https://api.exemplo.com'),
    );
  });

  it('devolve null para o texto que não é uma URL http ou https', () => {
    for (const text of [
      '',
      'exemplo.com',
      'não é uma url',
      'ftp://exemplo.com',
    ]) {
      expect(originOf(text)).toBeNull();
    }
  });
});

describe('changesOrigin', () => {
  const saved = 'https://api.exemplo.com/v1';

  it('vê a troca de servidor, de esquema e de porta', () => {
    for (const typed of [
      'https://outro.exemplo.com/v1',
      'http://api.exemplo.com/v1',
      'https://api.exemplo.com:8443/v1',
    ]) {
      expect(changesOrigin({ saved, typed })).toBe(true);
    }
  });

  it('não vê a troca de caminho nem de caixa', () => {
    for (const typed of [
      'https://api.exemplo.com/v2',
      'https://API.exemplo.com',
    ]) {
      expect(changesOrigin({ saved, typed })).toBe(false);
    }
  });

  it('não decide quando um dos lados não é uma URL', () => {
    expect(changesOrigin({ saved, typed: 'não é uma url' })).toBe(false);
    expect(changesOrigin({ saved: '', typed: saved })).toBe(false);
  });
});
