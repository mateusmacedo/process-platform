import { filledValues, noteOf } from './simulation-answers';

describe('filledValues', () => {
  it('deixa de fora o texto apagado e mantém a marca da caixa, desmarcada ou não', () => {
    expect(
      filledValues({ nome: 'Ana', obs: '', aceito: false, urgente: true }),
    ).toEqual({ nome: 'Ana', aceito: false, urgente: true });
  });

  it('devolve vazio quando nada foi preenchido', () => {
    expect(filledValues({})).toEqual({});
  });
});

describe('noteOf', () => {
  it('apara os espaços da observação', () => {
    expect(noteOf('  ok  ')).toBe('ok');
  });

  it('não manda a observação vazia ou só com espaços', () => {
    expect(noteOf('')).toBeUndefined();
    expect(noteOf('   ')).toBeUndefined();
  });
});
