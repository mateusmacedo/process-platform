import {
  isFilledText,
  isRecord,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import type { SimulationOutcome } from './process-simulation-contract';

export function textOrNull(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

/** O nome da tela; sem ele, o endereço ou o id que o identifica. */
export function nameOf(value: UnknownRecord, fallback: string): string {
  return isFilledText(value.name) ? value.name : fallback;
}

export function recordOrEmpty(value: unknown): UnknownRecord {
  return isRecord(value) ? value : {};
}

/** Os textos da lista; o que não é texto fica de fora. */
export function textsOf(value: unknown): string[] {
  return Array.isArray(value) ? value.filter(isFilledText) : [];
}

export function toOutcome(value: unknown): SimulationOutcome | null {
  if (!isRecord(value)) {
    return null;
  }
  const { kind, label } = value;
  return isFilledText(kind) && isFilledText(label) ? { kind, label } : null;
}
