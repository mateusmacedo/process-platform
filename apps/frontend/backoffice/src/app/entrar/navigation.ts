// WHY: carga completa da página, e não o roteador do Next, para o servidor e a sessão serem lidos com os cookies novos.
export function loadPage(url: string): void {
  window.location.assign(url);
}
