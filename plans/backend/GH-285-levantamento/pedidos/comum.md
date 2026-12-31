# Levantamento da base dos agentes operadores: regras comuns

Passo 1.1 da #286: conferir na `main` de hoje (`d53da60bb`) o que o plano escreveu em 29/12/2026 sobre a `4dcfaefb8`, e achar o que ainda precisa de decisão antes do código. Leia o plano `plans/backend/GH-285-agentes-operadores.md`, o relatório `plans/backend/GH-285-relatorio-de-decisoes.md` e os arquivos das partes do seu pedido em `plans/backend/GH-285-partes/`. A origem é `plans/backend/ai-operator/proposta-agentes-operadores.md`. As issues se leem com `gh issue view <n> -R mateusmacedo/process-platform`.

## Restrições, com o motivo

- Só leitura no código, na raiz do checkout principal. O único arquivo que você grava é o seu retorno. Outra sessão (jarvis) trabalha no painel, em `processos/description` e `quadro/details`.
- Nada de Gradle, `nx`, `pnpm`, testes, build, Docker ou Floci, nem compilar Java por outro caminho: a jarvis está usando a máquina e o ambiente local. O que só se prova rodando vai para o retorno como "a conferir rodando".
- Sem subagentes, sem commit, sem mudar nada no GitHub.
- Nada suposto: cada afirmação leva `arquivo:linha`, ADR ou issue. O que não deu para conferir é dito como "não conferido".
- Se uma restrição impedir o trabalho, pare nesse ponto e diga o que falta no retorno. Não contorne.
- Decisão já tomada pelo mantenedor (relatórios GH-285, GH-275 e GH-313) não volta como pergunta. Decisão técnica com caminho claro nas convenções do repositório também não: vá com a escolha e o porquê. Só é do mantenedor o que muda escopo, comportamento visto por quem usa, permissão, dado enviado para fora, custo, dependência nova, ou uma contradição entre fontes.

## Retorno

Grave o retorno completo, em português, no arquivo indicado no seu pedido, com: o que mudou desde 29/12 e afeta cada passo; o que cada passo encontra pronto, com o arquivo-modelo a seguir; as correções da milestone 38 da sua área, com a causa reproduzida na leitura e o ponto de mudança; as contradições; as decisões, cada uma com opções, o que ganha e perde, a recomendada, o porquê, a fonte e o primeiro passo que ela bloqueia; os riscos; e o que ficou a conferir rodando. Espere tudo dentro do seu turno e só encerre com o arquivo gravado.
