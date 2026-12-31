/** Comentário do card; o id só precisa ser único dentro do card. */
export interface CardComment {
  readonly id: string;
  /** Data e hora, ISO 8601. */
  readonly at: string;
  readonly author: string;
  readonly text: string;
  /** Id interno de quem escreveu, que é quem pode remover; só o comentário lido do serviço tem. */
  readonly authorId?: string;
  /** A revisão lida, que a exclusão leva; só o comentário lido do serviço tem. */
  readonly revision?: number;
}

/** Anexo do card: um link, ou um arquivo pequeno guardado como `data:` URL. */
export interface CardAttachment {
  readonly id: string;
  readonly name: string;
  readonly url: string;
  /** Data e hora, ISO 8601. */
  readonly at: string;
  /** Tamanho do arquivo, em bytes; link não tem. */
  readonly size?: number;
}

/** Card de outro quadro, gravado nos dois cards; código, título e quadro são cópias, para mostrar sem ler o outro. */
export interface CardRelation {
  readonly boardId: string;
  readonly boardName: string;
  readonly cardId: string;
  readonly key: string;
  readonly title: string;
}
