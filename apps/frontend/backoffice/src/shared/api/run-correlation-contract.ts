import {
  isFilledText,
  isRecord,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import { listOf } from './access-contract';

/**
 * O valor de uma chave de correlação na execução. A que nenhuma mensagem preencheu ainda não vem; a que sai dos dados do
 * processo vem desde o início, sem valor até o dado existir.
 */
export interface RunCorrelationKey {
  /** O id da chave nas definições da versão. */
  readonly key: string;
  /** O valor de cada propriedade, pelo id dela; vazio na chave sem valor. */
  readonly values: UnknownRecord;
  /** Os nomes das propriedades que não puderam ser calculadas; com um, a execução só recebe a mensagem endereçada. */
  readonly missing: readonly string[];
}

function textOrNull(value: unknown): string | null {
  return isFilledText(value) ? value : null;
}

/** Lê uma chave de correlação do contrato do `run`; `null` quando ela sai do formato. */
export function toCorrelationKey(value: unknown): RunCorrelationKey | null {
  if (!isRecord(value) || !isFilledText(value.key)) {
    return null;
  }
  const missing = listOf(value.missing ?? [], textOrNull);
  if (missing === null) {
    return null;
  }
  return {
    key: value.key,
    values: isRecord(value.values) ? value.values : {},
    missing,
  };
}
