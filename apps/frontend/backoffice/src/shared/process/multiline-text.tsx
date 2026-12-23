export interface MultilineTextProps {
  readonly text: string;
}

/** Um texto que mantém as quebras de linha, como o de um grupo no histórico. */
export function MultilineText({ text }: Readonly<MultilineTextProps>) {
  return <span className="multiline-text">{text}</span>;
}
