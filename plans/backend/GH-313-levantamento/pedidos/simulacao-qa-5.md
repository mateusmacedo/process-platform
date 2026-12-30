# Pedido ao qa: pacote 2, rodada 5 (painel e e2e)

Leia antes `regras-comuns.md` e os retornos `simulacao-qa-3.md`, `simulacao-qa-4.md` e `simulacao-frontend-1.md`.

1. **Specs que falham pela chave**, listados em "Para o qa" do `simulacao-frontend-1.md`: a chave entra na comparação (`expect.any(String)`) e, onde houver nova tentativa, prova que é a mesma. Inclua os quatro que só falham no `typecheck`.
2. **O que falta provar** (seção "Não testado" do frontend): `412` ao atualizar e ao excluir um conjunto, limite de 20 e tamanho máximo; no histórico, falha ao carregar mais e a tela sem `processes:update`; a chave igual na nova tentativa da gravação **automática** do rascunho.
3. **e2e** (`apps/frontend/backoffice-e2e/src`): os serviços simulados aceitam e cobram a chave nas gravações do `process`, dos planos, mapas e cancelamentos do `run` e da conferência do `task`, pelo contrato; os três avisos novos do navegador são aceitos; o percurso do conjunto de exemplo e o da volta a uma revisão batem com os rótulos reais da tela (leia os componentes, e não só o desenho).
4. Aprenda com a análise do PR anterior: o `it` afirma no próprio corpo (`S2699`), sem `async` sem `await`, ordenação com comparador.

Não rode o e2e (é da esteira). Vitest de um arquivo por vez e o `biome check` dos seus arquivos, pelo `~/.claude/bin/heavy-run`. O `frontend-353b` edita `src` ao mesmo tempo (chave em `migration-api.ts` e `task-api.ts`, divisão de arquivos grandes): os specs de migração e de tarefa ficam para o fim da sua rodada, depois de ler o que ele já tiver mudado. Retorno: `../retornos/simulacao-qa-5.md`.
