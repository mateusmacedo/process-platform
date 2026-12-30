# Pedido ao backend: permissões sobre sugestões de outras pessoas (#276, passo 1.4.3)

Objetivo: um papel com `suggestions:read` vê as sugestões de qualquer pessoa do espaço, e com `suggestions:manage`, junto com ela, também as cancela. Sem elas, cada um alcança só as próprias.

Pasta de trabalho: `.claude/worktrees/GH-276`. Valem as `regras-comuns.md`, trocando a pasta. Leia as entradas 37 a 39, 70 e 77 do relatório da GH-275.

1. **`access`**: `suggestions:read` e `suggestions:manage` no `Permission` e em tudo que enumera o catálogo (papéis de sistema, OpenAPI, testes). Diga no retorno o que acontece com o papel de administração dos espaços que já existem: se as permissões novas chegam sozinhas ou pedem migração, com `arquivo:linha`.
2. **Núcleo do `assistance`**: `AssistancePermission`, `ReadSuggestion` e `CancelSuggestion`. O dono sempre alcança a própria. Quem não é dono precisa de `suggestions:read` para ver, e das duas para cancelar, além da permissão da intenção. Quem não pode recebe a mesma resposta de hoje, sem revelar que a sugestão existe.
3. **Observabilidade**: o cancelamento por outra pessoa fica registrado com quem cancelou e a sugestão, sem o texto dela. Siga o vizinho.
4. **BFF**: confira se ele enumera ou filtra permissões. Se só repassa, diga onde conferiu e não mude nada.
5. **Testes**: o qa os escreve antes (`qa-276-permissao.md`), e quem orquestra confirma que falham pelo motivo certo. Faça passar sem mudá-los; se um deles estiver errado, diga por quê no retorno.

Fora: o rótulo na tela de papéis (`permission-labels.ts`) e os dados do e2e, que são do frontend. Nada de Gradle, commit ou push. Retorno em `../retornos/backend-276-permissao.md`, na GH-322.

## Decidido depois dos testes do qa (30/12/2026)

- Leia `plans/backend/GH-275-levantamento/retornos/qa-276-permissao.md`, na `GH-276`: ele traz a assinatura das duas constantes e a falha esperada de cada teste.
- O registro do cancelamento **não** é a porta de log que o qa propôs: o `CancelSuggestion` devolve um relatório com quem cancelou e se foi outra pessoa, como o `AnswerSuggestion` devolve o `SuggestionReport` (entrada 80 do relatório da GH-275). A linha de log entra com a borda REST, no passo 1.6. Diga no retorno a forma do relatório, para o qa escrever o teste.
