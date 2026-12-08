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

    book.note({ key: cardRevisionKey('k-1'), revision: 2 });
    book.note({ key: cardRevisionKey('k-1'), revision: 3 });

    expect(book.of(cardRevisionKey('k-1'))).toBe(3);
    expect(book.of(columnRevisionKey('k-1'))).toBeUndefined();
  });

  it('não troca a revisão lida pela revisão zero, que o serviço não deu', () => {
    const book = createRevisionBook();

    book.note({ key: boardRevisionKey('b-1'), revision: 4 });
    book.note({ key: boardRevisionKey('b-1'), revision: 0 });

    expect(book.of(boardRevisionKey('b-1'))).toBe(4);
  });
});

describe('cardTypeRevisionKey', () => {
  it('guarda a revisão do tipo de card à parte da dos outros recursos de mesmo id', () => {
    const book = createRevisionBook();

    book.note({ key: cardTypeRevisionKey('x-1'), revision: 5 });
    book.note({ key: cardRevisionKey('x-1'), revision: 2 });

    expect(book.of(cardTypeRevisionKey('x-1'))).toBe(5);
    expect(book.of(cardRevisionKey('x-1'))).toBe(2);
    expect(cardTypeRevisionKey('x-1')).not.toBe(boardRevisionKey('x-1'));
  });
});
