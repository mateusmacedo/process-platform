import type { TaskField } from '@/shared/api/task-contract';

/** Um formulário em que o CNPJ, obrigatório, só aparece para pessoa jurídica. */
export const CONDITIONAL_FIELDS: readonly TaskField[] = [
  {
    id: 'f-1',
    key: 'tipo',
    label: 'Tipo',
    type: 'choice',
    required: false,
    options: ['PF', 'PJ'],
  },
  {
    id: 'f-2',
    key: 'cnpj',
    label: 'CNPJ',
    type: 'text',
    required: true,
    visibleWhen: 'formulario.tipo == "PJ"',
  },
];

/** Como o cálculo das regras responde ao carregar, nos testes dos formulários. */
export const rulesLoad: { stall?: 'pending' | 'failed' } = {};

/** O módulo do cálculo que espera ou falha conforme `rulesLoad`; sem isso, é o real. */
export function stallableCelRules(actual: { readonly celFormRules: unknown }) {
  return {
    get celFormRules() {
      if (rulesLoad.stall === 'failed') {
        throw new Error('rede');
      }
      return rulesLoad.stall === 'pending'
        ? new Promise(() => undefined)
        : actual.celFormRules;
    },
  };
}
