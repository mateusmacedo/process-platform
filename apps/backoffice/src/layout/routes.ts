import type { RouteTitles } from './breadcrumbs';

/** Títulos que o breadcrumb mostra. Cada página nova do painel ganha uma entrada aqui. */
export const routeTitles: RouteTitles = {
  '/': 'Início',
  '/quadro': 'Quadro',
  '/processos': 'Processos',
  '/processos/execucao': 'Execuções',
  '/processos/tarefas': 'Tarefas',
  '/sem-acesso': 'Sem acesso',
};
