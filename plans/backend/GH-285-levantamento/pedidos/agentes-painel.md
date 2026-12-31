# Segunda rodada do painel e do BFF: agente do espaço (#286, passos 1.5, 1.6 e 1.8)

Leia `construcao-comum.md`, `contrato-revisao.md`, `contrato-agentes.md`, o ADR 0067 e os `AGENTS.md` do painel, do e2e e do BFF. O `access` é escrito ao mesmo tempo por outro agente: siga o contrato, e não o código dele.

**Seus arquivos**: `apps/backend/backoffice-bff/**`; em `apps/frontend/backoffice/src`, a administração do espaço, `shared/api/access-*` e o cliente novo dos agentes, `client-event-routes.ts`; os simulados e os testes do `access` em `apps/frontend/backoffice-e2e`; `docs/guides/backoffice-api.md`.

1. **BFF**: as rotas do contrato na lista explícita de `access_routes.go`, com os testes contra o OpenAPI do `access`.
2. **Tela**, na página do espaço: a seção "Agentes", com a chave do recurso (no molde do cartão da operação assistida, sem copiar o defeito de descartar o digitado quando a revisão muda), a lista, o cadastro e a edição. No formulário, a escolha do perfil mostra o que ele faz e oferece só os dados e as ações dele; desmarcar a fonte de uma citação desmarca a citação, com a explicação.
3. **Diretório**: o agente aparece em lista própria, com o indicador "IA" em texto, e não só por cor ou ícone.
4. **Estados**: carregando, vazio (com a ação de cadastrar), erro com nova tentativa, somente leitura para quem não tem `workspace:manage`, conflito de revisão que mostra o valor atual e mantém o digitado, chave desligada com agentes cadastrados e supervisora inativa ou fora do espaço, com o aviso do que isso causa.
5. **Remover a supervisora**: a recusa `supervisor_in_use` aparece com os agentes citados e o que fazer.
6. **Acessibilidade**: rótulo em todo campo, foco no primeiro erro, teclado no formulário inteiro e resultado anunciado.
7. **Testes**: unidade de cada estado e e2e contra o OpenAPI, com quem não tem `workspace:manage`.

Retorno em `retornos/agentes-painel.md`.
