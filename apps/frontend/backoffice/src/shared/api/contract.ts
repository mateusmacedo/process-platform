// NOTE: o conteúdo (`definition`) passa por aqui sem ser lido: quem o entende é a tela dona dele, com o leitor do
// formato que ela já grava no navegador.
export interface ProcessDefinitionDocument {
  readonly id: string;
  /** A partir de 1; sobe 1 a cada gravação. */
  readonly revision: number;
  /** Versão do formato de `definition`. */
  readonly schemaVersion: number;
  readonly definition: unknown;
}

/** Documento que ainda não foi gravado: a revisão quem dá é a criação. */
export type Unrevised<T> = Omit<T, 'revision'>;

export type NewProcessDefinitionDocument = Unrevised<ProcessDefinitionDocument>;
