/** O conteúdo e o nome com que ele é gravado. */
export interface SavedFile {
  readonly blob: Blob;
  readonly fileName: string;
}

/**
 * WHY: o navegador só começa a gravar o arquivo depois do clique; liberar o endereço na mesma hora pode cancelar o
 * download. O FileSaver.js, a referência para isso, espera 40 s.
 */
const RELEASE_DELAY_MS = 40_000;

/** Entrega o arquivo baixado ao navegador, que o grava com o nome dele. */
export function saveFile(file: SavedFile): void {
  const url = URL.createObjectURL(file.blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = file.fileName;
  link.rel = 'noopener';
  document.body.append(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), RELEASE_DELAY_MS);
}
