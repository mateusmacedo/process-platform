/** Texto comparável: minúsculo e sem acento, com os espaços das pontas preservados. */
export function foldedText(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase();
}

/** Texto comparável sem os espaços das pontas, para "decisao " achar "Decisão". */
export function normalizedText(text: string): string {
  return foldedText(text).trim();
}
