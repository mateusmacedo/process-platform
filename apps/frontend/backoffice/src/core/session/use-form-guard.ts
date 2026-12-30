'use client';

import { useState } from 'react';

import { useSwitchGuard } from './switch-guards';

export interface FormGuardParams {
  /** O que a pessoa preenche, em dados simples: texto, número, booleano, lista ou objeto. */
  readonly value: unknown;
  /** O valor sem nada a perder, quando ele muda com o que é gravado; sem ele, vale o do primeiro desenho. */
  readonly pristine?: unknown;
}

/**
 * A inscrição de todo formulário na guarda de saída: trocar de espaço, "Sair", voltar e fechar a aba perguntam
 * enquanto o preenchido difere do valor sem nada a perder.
 */
export function useFormGuard({ value, pristine }: FormGuardParams): void {
  const [opening] = useState(value);
  const reference = pristine === undefined ? opening : pristine;
  useSwitchGuard({
    hasChanges: JSON.stringify(value) !== JSON.stringify(reference),
  });
}
