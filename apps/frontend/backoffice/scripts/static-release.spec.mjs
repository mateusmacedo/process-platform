// @vitest-environment node

import {
  filesToSend,
  isImmutable,
  objectsToRetire,
  RETIRED_STORAGE_CLASS,
} from './static-release.mjs';

const CHUNK = '_next/static/chunks/a1b2.js';
const ICON = 'favicon.ico';

const file = (key, sha256 = 'soma') => ({ key, size: 10, sha256 });
const live = (key, sha256) => ({
  key,
  size: 10,
  sha256,
  storageClass: 'STANDARD',
});
const retired = (key) => ({ key, storageClass: RETIRED_STORAGE_CLASS });
const bucket = (...objects) =>
  new Map(objects.map((object) => [object.key, object]));

describe('arquivos a enviar', () => {
  it('envia o que o bucket não tem', () => {
    expect(filesToSend([file(CHUNK)], bucket())).toEqual([file(CHUNK)]);
  });

  it('mantém o arquivo com hash no nome que já está no bucket', () => {
    expect(filesToSend([file(CHUNK)], bucket(live(CHUNK)))).toEqual([]);
  });

  it('envia de novo o arquivo que chegou cortado ao bucket', () => {
    const cut = { ...live(CHUNK), size: 4 };

    expect(filesToSend([file(CHUNK)], bucket(cut))).toEqual([file(CHUNK)]);
  });

  it('envia de novo o aposentado, para ele não expirar com a versão no ar', () => {
    expect(filesToSend([file(CHUNK)], bucket(retired(CHUNK)))).toEqual([
      file(CHUNK),
    ]);
  });

  it('compara o conteúdo do arquivo de nome fixo', () => {
    const objects = bucket(live(ICON, 'antiga'));

    expect(filesToSend([file(ICON, 'antiga')], objects)).toEqual([]);
    expect(filesToSend([file(ICON, 'nova')], objects)).toEqual([
      file(ICON, 'nova'),
    ]);
  });
});

describe('objetos a aposentar', () => {
  it('aposenta só o que não é da versão e ainda não foi aposentado', () => {
    const outdated = live('_next/static/chunks/velho.js');

    expect(
      objectsToRetire(
        [file(CHUNK)],
        bucket(live(CHUNK), outdated, retired('_next/static/chunks/0.js')),
      ),
    ).toEqual([outdated]);
  });
});

describe('arquivo com hash no nome', () => {
  it('é só o de _next/static', () => {
    expect(isImmutable(CHUNK)).toBe(true);
    expect(isImmutable(ICON)).toBe(false);
  });
});
