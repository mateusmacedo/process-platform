import {
  boardRevisionKey,
  cardRevisionKey,
  cardTypeRevisionKey,
  columnRevisionKey,
  createRevisionBook,
} from './revision-book';

describe('createRevisionBook', () => {
  it('guarda a última revisão lida de cada recurso', () => {
    const book = createRevisionBook();

    book.note(cardRevisionKey('k-1'), 2);
    book.note(cardRevisionKey('k-1'), 3);

    expect(book.of(cardRevisionKey('k-1'))).toBe(3);
    expect(book.of(columnRevisionKey('k-1'))).toBeUndefined();
  });

  it('não troca a revisão lida pela revisão zero, que o serviço não deu', () => {
    const book = createRevisionBook();

    book.note(boardRevisionKey('b-1'), 4);
    book.note(boardRevisionKey('b-1'), 0);

    expect(book.of(boardRevisionKey('b-1'))).toBe(4);
  });
});

describe('cardTypeRevisionKey', () => {
  it('guarda a revisão do tipo de card à parte da dos outros recursos de mesmo id', () => {
    const book = createRevisionBook();

    book.note(cardTypeRevisionKey('x-1'), 5);
    book.note(cardRevisionKey('x-1'), 2);

    expect(book.of(cardTypeRevisionKey('x-1'))).toBe(5);
    expect(book.of(cardRevisionKey('x-1'))).toBe(2);
    expect(cardTypeRevisionKey('x-1')).not.toBe(boardRevisionKey('x-1'));
  });
});
