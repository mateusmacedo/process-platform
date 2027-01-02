import type { DescriptionMode } from './description-session';

export interface DescriptionWords {
  readonly title: string;
  readonly field: string;
  readonly leave: string;
  /** A resposta que não muda nada no desenho. */
  readonly nothing: string;
}

export const DESCRIPTION_WORDS: Readonly<
  Record<DescriptionMode, DescriptionWords>
> = {
  describe: {
    title: 'Descrever processo',
    field: 'Descrição do processo',
    leave: 'Continuar à mão',
    nothing: 'A resposta não trouxe nenhum bloco.',
  },
  instruct: {
    title: 'Assistência',
    field: 'O que mudar no processo',
    leave: 'Fechar',
    nothing: 'A resposta não trouxe nenhuma mudança.',
  },
};
