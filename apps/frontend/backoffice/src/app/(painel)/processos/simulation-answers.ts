import type { FieldInputValue, FieldValues } from '@/shared/process/fields';
import { filledLines } from '@/shared/process/item-values';

/** O valor que vai na resposta; `undefined` quando ele fica de fora (o texto apagado ou a lista sem linha preenchida). */
function filledValue(value: FieldInputValue): FieldInputValue | undefined {
  if (typeof value === 'boolean') {
    return value;
  }
  if (typeof value === 'string') {
    return value === '' ? undefined : value;
  }
  const lines = filledLines(value);
  return lines.length === 0 ? undefined : lines;
}

/**
 * Só os campos com valor: o texto apagado fica de fora, a marca da caixa, desmarcada ou não, vai sempre, e a lista de
 * valores vai sem as linhas em branco, que o processo recusaria.
 */
export function filledValues(values: FieldValues): FieldValues {
  const filled: Record<string, FieldInputValue> = {};
  for (const [id, value] of Object.entries(values)) {
    const kept = filledValue(value);
    if (kept !== undefined) {
      filled[id] = kept;
    }
  }
  return filled;
}

/** A observação digitada; vazia ou só com espaços, não vai na resposta. */
export function noteOf(text: string): string | undefined {
  const trimmed = text.trim();
  return trimmed === '' ? undefined : trimmed;
}
