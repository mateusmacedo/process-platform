import type { FieldValues } from '@/shared/process/fields';

/** Só os campos com valor: o texto apagado fica de fora, e a marca da caixa, desmarcada ou não, vai sempre. */
export function filledValues(values: FieldValues): FieldValues {
  const filled: Record<string, string | boolean> = {};
  for (const [id, value] of Object.entries(values)) {
    if (value !== '') {
      filled[id] = value;
    }
  }
  return filled;
}

/** A observação digitada; vazia ou só com espaços, não vai na resposta. */
export function noteOf(text: string): string | undefined {
  const trimmed = text.trim();
  return trimmed === '' ? undefined : trimmed;
}
