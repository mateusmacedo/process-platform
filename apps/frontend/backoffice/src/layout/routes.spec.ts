import { breadcrumbs } from './breadcrumbs';
import { routeTitles } from './routes';

describe('routeTitles', () => {
  it('põe as execuções dentro de Processos na trilha', () => {
    expect(breadcrumbs('/processos/execucao', routeTitles)).toEqual([
      { label: 'Início', href: '/' },
      { label: 'Processos', href: '/processos' },
      { label: 'Execuções', href: '/processos/execucao' },
    ]);
  });

  it('põe as intervenções dentro de Processos na trilha', () => {
    expect(breadcrumbs('/processos/intervencoes', routeTitles)).toEqual([
      { label: 'Início', href: '/' },
      { label: 'Processos', href: '/processos' },
      { label: 'Intervenções', href: '/processos/intervencoes' },
    ]);
  });

  it('põe as conexões em um passo próprio da trilha', () => {
    expect(breadcrumbs('/administracao/conexoes', routeTitles)).toEqual([
      { label: 'Início', href: '/' },
      { label: 'Conexões', href: '/administracao/conexoes' },
    ]);
  });

  it('deixa o editor de processos como o passo Processos', () => {
    expect(breadcrumbs('/processos', routeTitles)).toEqual([
      { label: 'Início', href: '/' },
      { label: 'Processos', href: '/processos' },
    ]);
  });
});
