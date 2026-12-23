import { useLayoutEffect, useRef } from 'react';

import type { StepField } from '@/shared/process/fields';

/** Foco no primeiro elemento da lista que existe e pode recebê-lo. */
export function focusFirst(ids: readonly string[]) {
  for (const id of ids) {
    const element = document.getElementById(id);
    if (element !== null && !element.matches(':disabled')) {
      element.focus();
      return;
    }
  }
}

/** O elemento com o foco saiu da tela ou foi desligado: o navegador leva o foco para o corpo da página. */
function hasLostFocus(): boolean {
  const { activeElement, body } = document;
  return (
    activeElement === null ||
    activeElement === body ||
    activeElement.matches(':disabled')
  );
}

export interface FocusRecoveryParams {
  readonly fields: readonly StepField[];
  readonly canUndo: boolean;
  readonly canRedo: boolean;
  /** Ids de quem recebe o foco perdido, na ordem de preferência. */
  readonly targets: readonly string[];
}

/**
 * Devolve o foco ao construtor quando uma mudança nos campos ou no histórico o deixa sem dono: desfazer pode tirar da
 * tela o campo com o foco ou desligar o próprio botão.
 *
 * WHY: é um efeito, e não parte da ação, porque o atalho de desfazer é tratado no editor, fora do construtor. A
 * comparação com o que já foi visto deixa a abertura da janela de fora, quando o foco ainda é da própria janela.
 */
export function useFocusRecovery({
  fields,
  canUndo,
  canRedo,
  targets,
}: Readonly<FocusRecoveryParams>) {
  const seen = useRef({ fields, canUndo, canRedo });
  useLayoutEffect(() => {
    const before = seen.current;
    const changed =
      before.fields !== fields ||
      before.canUndo !== canUndo ||
      before.canRedo !== canRedo;
    seen.current = { fields, canUndo, canRedo };
    if (changed && hasLostFocus()) {
      focusFirst(targets);
    }
  }, [fields, canUndo, canRedo, targets]);
}
