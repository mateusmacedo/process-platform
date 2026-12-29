/**
 * O que a publicação muda no bucket dos estáticos, a partir dos arquivos da versão e do que o bucket tem.
 *
 * WHY: um arquivo aposentado continua no bucket por um prazo, para a aba aberta na versão antiga. Quem o apaga é a regra
 * de expiração do bucket, pela etiqueta; aqui só se decide o que enviar e o que aposentar.
 */

/** NOTE: a listagem do S3 mostra a classe de armazenamento, e não a etiqueta: é por ela que se sabe quem já saiu do ar. */
export const RETIRED_STORAGE_CLASS = 'STANDARD_IA';

const IMMUTABLE_PREFIX = '_next/static/';

/** NOTE: o nome dos arquivos de `_next/static` muda com o conteúdo; os demais trocam de conteúdo com o mesmo nome. */
export const isImmutable = (key) => key.startsWith(IMMUTABLE_PREFIX);

const isRetired = (object) => object.storageClass === RETIRED_STORAGE_CLASS;

/** WHY: o tamanho pega o envio cortado; o conteúdo do arquivo com hash no nome não muda, e a soma dele é dispensada. */
function isUpToDate(file, object) {
  if (object === undefined || isRetired(object)) return false;
  if (object.size !== file.size) return false;
  return isImmutable(file.key) || object.sha256 === file.sha256;
}

export function filesToSend(files, objects) {
  return files.filter((file) => !isUpToDate(file, objects.get(file.key)));
}

export function objectsToRetire(files, objects) {
  const current = new Set(files.map((file) => file.key));
  return [...objects.values()].filter(
    (object) => !current.has(object.key) && !isRetired(object),
  );
}
