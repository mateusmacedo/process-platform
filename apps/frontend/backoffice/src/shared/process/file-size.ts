const sizeFormat = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });

/** O tamanho como a pessoa lê: `183 B`, `1,5 KB` ou `2 MB`. */
export function formatBytes(bytes: number): string {
  if (bytes < 1024) {
    return `${bytes} B`;
  }
  return bytes < 1024 * 1024
    ? `${sizeFormat.format(bytes / 1024)} KB`
    : `${sizeFormat.format(bytes / (1024 * 1024))} MB`;
}
