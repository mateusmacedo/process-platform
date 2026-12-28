---
paths:
  - "**/*.go"
  - "**/*.java"
  - "**/serverless.yml"
---

# BFF, APIs de domínio e provedor de identidade

A decisão está no [ADR 0021](../../../../docs/adr/0021-identidade-com-cognito-e-servico-access.md). Referência viva: o `backoffice-bff`, em Go, que hoje cuida da sessão do painel.

Todo frontend fala com as APIs por um BFF (backend for frontend) próprio. A API de domínio serve qualquer cliente e não é moldada por tela.

## Quem faz o quê

| Peça               | Faz                                                                                                              | Não faz                                                             |
| ------------------ | ---------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------- |
| **API de domínio** | Regra de negócio, autorização a cada uso, validação do JWT `Bearer`, contrato próprio (OpenAPI)                  | Cookie, sessão de navegador, rota ou campo criado para uma tela     |
| **BFF**            | Sessão (entrar, cookie, renovar, sair), troca do cookie pelo `Bearer`, composição e adaptação para um frontend   | Regra de negócio, decisão de autorização, dado de negócio próprio   |

## Limite do BFF

**OBRIGATÓRIO.** O BFF cuida de três coisas: sessão, tradução e composição.

- **Sessão**: fala com o provedor de identidade, grava e renova o cookie `HttpOnly` e encerra a sessão.
- **Tradução**: troca o cookie pelo `Bearer` do usuário, adapta nomes e formatos ao frontend e repassa o `code` de erro da API.
- **Composição**: junta respostas de mais de uma API numa só, em paralelo e com limite de concorrência.

[O QUE FAZER]: pôr a regra de negócio, a validação de domínio, o cálculo e a decisão de permissão na API de domínio, e chamá-la pelo BFF.
[PROIBIÇÃO]: implementar no BFF regra de negócio, validação de domínio, cálculo, decisão de permissão ou gravação de dado de negócio.
[MOTIVO]: porque a regra escrita no BFF não vale para os outros clientes (outro frontend, integração, fila), e a API deixa de ser a única fonte da verdade. O BFF vira um segundo backend.

Na dúvida, pergunte: "se outro cliente precisasse disto, a regra teria de ser escrita de novo?". Se sim, ela é da API.

Mais limites:

- **Um BFF por frontend.** Dois frontends não dividem BFF; o que os dois precisam é da API.
- **Sem dado próprio.** O BFF não declara tabela, fila nem bucket. O estado da sessão vai no cookie; guardar sessão em outro lugar é decisão de ADR.
- **Identidade do usuário, não a do BFF.** O BFF chama a API com o `Bearer` de quem está logado, e a API autoriza de novo. Ele não usa uma credencial própria para agir em nome do usuário.
- **Sem atalho para o dado.** O BFF chama a API de domínio; não lê o banco nem a fila dela.
- **Filtrar campo para a tela não é autorizar.** O que a pessoa não pode ver, a API não devolve.

## Provedor de identidade trocável

**OBRIGATÓRIO.** O provedor de hoje é o Cognito, e o código precisa aceitar outro (Keycloak) sem ser reescrito.

- **No BFF**, tudo o que fala com o provedor fica atrás de três portas do núcleo, na língua do domínio:
  - `IdentityVerifier`: conferir o ID token, com as chaves lidas do `/.well-known/openid-configuration` do emissor;
  - `SessionRenewer`: renovar e revogar a sessão;
  - `PasswordProvider`: conferir a senha, trocar a temporária, mandar o código, definir a senha nova e encerrar as sessões. As chamadas próprias do Cognito (`AdminInitiateAuth`, `GetTokensFromRefreshToken`, `ForgotPassword` e as demais) ficam **só** em `internal/cognito`, e o núcleo recebe os erros já traduzidos.
- **Senha e código não são guardados nem registrados**: passam pelo corpo do pedido, nunca pelo endereço, e não entram em log, medida, trace, cookie nem mensagem de erro. Rota nova que os receba entra no teste que procura por eles (`sign_in_routes_test.go`).
- **A recusa não diz se a conta existe**: usuário desconhecido e senha errada respondem igual, e o pedido de código responde sempre `204`, com o motivo só no log e na medida.
- **Na API**, o emissor, o endereço do JWKS, o caminho do claim de grupos e o claim do cliente vêm de configuração. Nenhum nome de claim de provedor (`cognito:groups`, `realm_access`) escrito no código.
- **No núcleo**, a administração de usuários e grupos é uma porta na língua do domínio. Tipo ou SDK do provedor só no adaptador.
- **Nos dados**, a pessoa tem um ID interno, e o par emissor e `sub` é só o vínculo com o provedor. O `sub` não é chave de dado de negócio.

## Limite da API de domínio

**OBRIGATÓRIO.**

- Rota, campo ou formato novo nasce de uma necessidade do domínio, e não de uma tela. O que só uma tela precisa (junção, renomeação, recorte) fica no BFF.
- A API não lê cookie nem conhece o endereço do frontend. O CORS de navegador é do BFF.
- A API valida o JWT num ponto central da entrada (rule `security` da raiz) e não confia em papel ou permissão que o BFF mande fora do token.
