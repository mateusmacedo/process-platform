import type { FieldType } from '../model/structure-field-edits';
import { STRUCTURE_LIMITS } from '../model/structure-fields';
import type { FieldAt } from '../model/structure-issues';

/** O nome de cada tipo de campo na tela. */
export const FIELD_TYPE_LABEL: Readonly<Record<FieldType, string>> = {
  text: 'Texto',
  date: 'Data',
  choice: 'Opção de uma lista',
  number: 'Número',
  boolean: 'Sim ou não',
  group: 'Grupo de campos',
  list: 'Lista',
};

export const LAST_LEVEL_NOTE = `Aqui não cabe um grupo de campos: a estrutura vai até ${STRUCTURE_LIMITS.levels} níveis.`;

/** Os textos da lista de campos da raiz ou de um grupo. */
export interface FieldListTexts {
  readonly legend: string;
  readonly empty: string;
  /** O nome acessível do botão de adicionar, que diz onde o campo entra. */
  readonly add: string;
}

export const ROOT_TEXTS: FieldListTexts = {
  legend: 'Campos da estrutura',
  empty: 'Sem campos: o erro que usa este item não leva dados.',
  add: 'Adicionar campo',
};

/** O caminho do campo como a tela o mostra, inclusive o do campo que o documento traz sem nome. */
export function shownPath({ field, path }: FieldAt): string {
  return field.name === '' ? `${path}sem nome` : path;
}

/** Os textos da lista de campos de dentro, com o caminho do grupo para quem usa leitor de tela. */
export function innerTexts(at: FieldAt): FieldListTexts {
  const shown = shownPath(at);
  return {
    legend:
      at.field.type === 'list'
        ? `Campos de cada item de ${shown}`
        : `Campos de ${shown}`,
    empty: 'Nenhum campo neste grupo.',
    add: `Adicionar campo em ${shown}`,
  };
}

interface AddingParams {
  readonly level: number;
  /** Quantos campos o grupo já tem. */
  readonly count: number;
  /** Quantos campos a estrutura inteira já tem. */
  readonly total: number;
}

/** Por que não cabe mais um campo aqui; `undefined` quando cabe. */
export function addingRefusal(params: AddingParams): string | undefined {
  const { level, count, total } = params;
  if (level > STRUCTURE_LIMITS.levels) {
    return `A estrutura vai até ${STRUCTURE_LIMITS.levels} níveis.`;
  }
  if (count >= STRUCTURE_LIMITS.fieldsPerGroup) {
    return `Aqui cabem até ${STRUCTURE_LIMITS.fieldsPerGroup} campos.`;
  }
  if (total >= STRUCTURE_LIMITS.totalFields) {
    return `A estrutura inteira tem até ${STRUCTURE_LIMITS.totalFields} campos, contados os de dentro dos grupos.`;
  }
  return undefined;
}

/** Por que a lista de opções não serve; `undefined` quando serve. */
export function optionsRefusal(options: readonly string[]): string | undefined {
  if (options.length === 0) {
    return 'Informe ao menos uma opção.';
  }
  if (options.length > STRUCTURE_LIMITS.options) {
    return `Use até ${STRUCTURE_LIMITS.options} opções.`;
  }
  const tooLong = options.some(
    (option) => option.length > STRUCTURE_LIMITS.optionLength,
  );
  return tooLong
    ? `Cada opção tem até ${STRUCTURE_LIMITS.optionLength} caracteres.`
    : undefined;
}

interface LossParams {
  readonly path: string;
  /** Quantos campos a troca apaga, contados os de todos os níveis. */
  readonly count: number;
}

export function lossQuestion({ path, count }: LossParams): string {
  const lost =
    count === 1 ? 'o campo de dentro' : `os ${count} campos de dentro`;
  return `Trocar o tipo de "${path}" apaga ${lost}.`;
}
