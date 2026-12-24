/** Texto comparável: minúsculo e sem acento, para "decisao" achar "Decisão". */
export function normalizedText(text: string): string {
  return text
    .normalize('NFD')
    .replace(/\p{Diacritic}/gu, '')
    .toLowerCase()
    .trim();
}
