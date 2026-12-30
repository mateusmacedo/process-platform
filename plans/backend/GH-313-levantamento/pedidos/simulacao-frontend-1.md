# Pedido ao frontend: exemplos, histórico, chave e medidas (pacote 2, passos C1 e C2)

Leia antes `regras-comuns.md`, `../desenho-pacote-2.md` (seções 2, 4, 5, 6 e 7), `../retornos/simulacao-qa-3.md` (os textos de tela que o e2e fixa e os testes vermelhos), a entrada 81 do relatório, o `openapi.yaml` do `process` e o `AGENTS.md` do backoffice.

1. **Chave**: toda gravação do `process`, de conexão e de parceiro manda `Idempotency-Key`, pelo gancho de intenção que o acesso já usa (`useIntentKey`). Na gravação automática do rascunho, a intenção é (revisão esperada, documento): a nova tentativa repete a chave, e o documento novo troca.
2. **Conjuntos de exemplo** na janela da simulação, com todos os estados da seção 4. A resposta recusada ao carregar diz a etapa e o campo; nada é apagado sozinho.
3. **Histórico do rascunho**, com comparação e volta. A alteração local não gravada pede confirmação; o `412` explica e oferece recarregar; foco e anúncio como a seção 4.
4. **Medidas**: `web_vital`, `screen_ready` e `action_abandoned`, com fila e cota próprias (60 por aba), sem texto digitado, endereço completo ou identificador. Liste no retorno as telas e as ações cobertas.
5. Testes do Vitest para o que o qa listou em "Não coberto" e que é da tela, vermelhos antes do código, com a sabotagem de cada um.

Seus arquivos: `apps/frontend/backoffice`. O e2e é do qa. Um arquivo do Vitest por vez, pelo `~/.claude/bin/heavy-run`. Retorno: `../retornos/simulacao-frontend-1.md`.
