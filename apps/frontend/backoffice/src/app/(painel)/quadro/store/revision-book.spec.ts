import {
  boardRevisionKey,
  cardRevisionKey,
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
