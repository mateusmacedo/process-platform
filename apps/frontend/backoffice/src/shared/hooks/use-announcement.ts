import { useState } from 'react';

export interface Announcement {
  readonly text: string;
  /** Muda a cada aviso, inclusive quando o texto é o mesmo. */
  readonly turn: number;
}

const SILENCE: Announcement = { text: '', turn: 0 };

/**
 * O aviso para o leitor de tela.
 *
 * WHY: o leitor só fala quando o conteúdo muda, e a mesma ação repetida depois de um desfazer tem o mesmo texto. Com o
 * `turn` como `key` de quem mostra o texto, cada aviso é um nó novo.
 */
export function useAnnouncement() {
  const [announcement, setAnnouncement] = useState(SILENCE);
  function announce(text: string) {
    setAnnouncement(({ turn }) => ({ text, turn: turn + 1 }));
  }
  return { announcement, announce };
}
