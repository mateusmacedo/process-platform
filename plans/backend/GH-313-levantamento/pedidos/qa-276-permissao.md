# Pedido ao qa: testes da permissão das sugestões (#276, passo 1.4.3), antes do código

Trabalhe em `.claude/worktrees/GH-276`. Valem as `regras-comuns.md`, com essa pasta no lugar da `GH-322`. Leia o `backend-276-permissao.md` (o pedido que virá depois do seu) e as entradas 70 e 77 do `GH-275-relatorio-de-decisoes.md`.

Escreva os testes que provam, em cada camada que aquele pedido toca:

- papel sem as duas permissões só alcança as próprias sugestões; a de outra pessoa responde como inexistente;
- papel só com a de ver lê a de outra pessoa, e não cancela; papel só com a de cancelar não ganha a leitura por isso;
- papel com as duas alcança as do espaço, e nunca as de outro espaço;
- pessoa com as duas, mas sem a permissão da intenção, é recusada;
- o cancelamento por outra pessoa fica registrado com quem cancelou e a sugestão, sem o texto dela;
- lista de candidatos vazia e ausente são distintas na ida e volta do `GraphDocument`;
- o catálogo do `access` tem as duas, e os papéis padrão as recebem como as entradas dizem.

Cada teste falha na asserção, e não por falta de compilação: se faltar um tipo, diga qual assinatura o backend precisa entregar antes. O retorno diz, por teste, a falha esperada e o comando.

Retorno: `plans/backend/GH-275-levantamento/retornos/qa-276-permissao.md`, na `GH-276`.
