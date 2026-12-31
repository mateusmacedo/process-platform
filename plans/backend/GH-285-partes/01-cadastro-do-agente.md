# Agentes operadores, parte 1 (#286): cadastro do agente

Issue: [#286](https://github.com/mateusmacedo/process-platform/issues/286) | Mãe: [#285](https://github.com/mateusmacedo/process-platform/issues/285) | Pontos: 8 | Prioridade: P1 | Depende de: nada | Libera: partes 2 e 3 | Plano geral: [GH-285-agentes-operadores.md](../GH-285-agentes-operadores.md)

O escopo e os critérios de aceite estão na issue. Aqui ficam a evidência, os passos e os riscos.

## Estado atual, com a evidência (29/12/2026)

- O vínculo do `access` é de uma pessoa: `Membership(workspace, person, roles, version, status, invitedAt, attributes)`, em `apps/backend/access/core/src/main/java/dev/processplatform/access/core/domain/model/Membership.java`.
- O catálogo tem 18 permissões (`Permission.java`), e nenhuma fala de agente.
- As rotas do `access` cobrem pessoas, espaços, agrupamentos, convites, membros e papéis (`apps/backend/access/openapi/openapi.json`). O `PATCH /workspaces/{id}` só renomeia, e não há configuração por espaço.
- O `access` não consulta nenhum serviço, e todos o consultam: ele não pode passar a consultar outro sem criar ciclo (ADR 0024).
- A mudança do diretório fica em linha de log, sem pessoa nem valor (ADR 0058, item 5).
- O catálogo de atividades é o modelo do catálogo de perfis: uma entrada imutável por versão em `packages/contracts`, lida como recurso (ADR 0044).
- A tela do espaço fica em `apps/frontend/backoffice/src/app/(painel)/administracao/espacos/espaco/`, com os painéis de diretório, membros e papéis.

## Passos

- [x] 1.1 Conferir a base na revisão de trabalho e escrever o ADR dos agentes: identidade, perfil, política, concessão, executor e a chave do espaço. Pronto quando o ADR está no índice e o que mudou desde 29/12 está no Registro do plano geral.
- [x] 1.2 Catálogo de perfis em `packages/contracts`, com o perfil de triagem de finalidade na versão 1 e a conferência do projeto. Pronto quando o `validate` do `contracts` passa com exemplos válidos e inválidos.
- [x] 1.3 `access`: o agente do espaço (identificador, nome, situação, supervisora, perfil e versão, fornecedor, campos e ações) e a chave `agent_operators`, com os casos de uso de criar, alterar, ler e listar. Pronto quando os testes do núcleo cobrem outro espaço, supervisora que não é membro ativo e perfil que não existe.
- [x] 1.4 Rotas, OpenAPI e persistência na tabela do `access`, sem tabela nova. Pronto quando os testes da aplicação passam e o OpenAPI gerado mostra as rotas.
- [x] 1.5 BFF: rotas e conferência contra o OpenAPI. Pronto quando o `go test` do BFF passa.
- [x] 1.6 Painel: a seção "Agentes" na página do espaço, a chave do recurso, e o agente no diretório com o indicador "IA". Pronto quando os estados têm teste de unidade e o e2e passa contra o OpenAPI.
- [x] 1.7 Observabilidade: linha de criação e de alteração, medida de recusas e o painel de acesso. Pronto quando cada sinal tem teste.
- [x] 1.8 Documentação: README e `AGENTS.md` do `access`, guia da API do painel e mapa de `docs/`. Pronto quando as checagens de texto passam.
- [ ] 1.9 Checagens locais, PR em rascunho, esteira verde e merge; depois, a conferência pela tela no Floci. Pronto quando a #286 fecha com a prova de cada critério.

## Riscos e o que conferir

- **O agente não é membro**: a regra de "o membro precisa de ao menos um papel" não vale para ele. Tratar o agente como vínculo com papel daria a ele permissão de pessoa.
- **Limite do item**: os agentes ficam na partição do espaço. Conferir o limite de 400 KB do item e o de 100 ações por transação, como no diretório.
- **Perfil versionado**: o cadastro guarda a versão escolhida, e versão nova não muda quem já está cadastrado.
