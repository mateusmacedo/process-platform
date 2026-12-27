import { decodedText } from './contract-text';

const NAME = '<element name="Descrição"/>';
const LATIN_HEADER = '<?xml version="1.0" encoding="ISO-8859-1"?>';

function latinBytes(text: string): Uint8Array {
  return Uint8Array.from(text, (letter) => letter.charCodeAt(0));
}

function wideBytes(text: string): Uint8Array {
  const units = Uint16Array.from(`\ufeff${text}`, (letter) =>
    letter.charCodeAt(0),
  );
  return new Uint8Array(units.buffer);
}

describe('decodedText', () => {
  it('lê o texto sem declaração como UTF-8', () => {
    expect(decodedText(new TextEncoder().encode(NAME))).toBe(NAME);
  });

  it('mantém o acento do XML em ISO-8859-1', () => {
    const text = `${LATIN_HEADER}\n${NAME}`;

    expect(decodedText(latinBytes(text))).toBe(text);
  });

  it('segue a marca do começo do arquivo, e não a declaração', () => {
    const marked = new TextEncoder().encode(`\ufeff${LATIN_HEADER}${NAME}`);

    expect(decodedText(marked)).toBe(`${LATIN_HEADER}${NAME}`);
    expect(decodedText(wideBytes(NAME))).toBe(NAME);
  });

  it('ignora a declaração de UTF-16 que os bytes desmentem', () => {
    const text = `<?xml version="1.0" encoding="utf-16"?>${NAME}`;

    expect(decodedText(new TextEncoder().encode(text))).toBe(text);
  });

  it('não procura a declaração no meio do texto', () => {
    const text = `openapi: 3.0.3 # ${LATIN_HEADER} ação`;

    expect(decodedText(new TextEncoder().encode(text))).toBe(text);
  });

  it('recusa a codificação que o navegador não conhece', () => {
    const text = '<?xml version="1.0" encoding="inventada"?><a/>';

    expect(() => decodedText(latinBytes(text))).toThrow(RangeError);
  });
});
