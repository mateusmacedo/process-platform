# Escopo das definições: o projeto, salvo pedido explícito de global

Definição do mantenedor (30/11/2026): tudo o que ele define numa sessão deste repositório vale **só no contexto do projeto**, a não ser que ele diga explicitamente que é global.

Esta rule não tem `paths:`: vale em toda sessão e para qualquer tarefa, em qualquer escopo do repositório.

## A regra

- **OBRIGATÓRIO**: regra, convenção, preferência ou instrução dada pelo mantenedor é gravada **nos arquivos do projeto**: rule em `<escopo>/.agents/rules/`, `AGENTS.md` do escopo, skill, ADR ou documentação, conforme o [`.agents/README.md`](../README.md).
- **PROIBIDO**: por causa de uma definição dada aqui, criar ou alterar qualquer coisa fora do repositório: `~/.claude/` (rules, `CLAUDE.md`, settings, hooks, skills), configuração global de ferramenta ou outro repositório.
- **MOTIVO**: em 30/11/2026, o mantenedor pediu que a regra da tela (rule `frontend-delivery`) virasse "regra no projeto e instruções do assistente", e o assistente criou também uma rule em `~/.claude/rules/`, que passaria a valer em todos os repositórios dele. Ele precisou mandar desfazer.

## Como ler o pedido

- "Instruções do assistente", "regra", "sempre", "nunca mais", "imediatamente" e "em toda sessão" **não** significam global. Neste repositório, as instruções do assistente são os arquivos de `.agents/` e os `AGENTS.md`.
- Só é global quando o pedido diz isso com as próprias palavras: "global", "para todos os projetos", "no `~/.claude`", "na minha configuração global".
- Sem essas palavras não há dúvida a tirar: o destino é o projeto. Grave no projeto e diga em qual arquivo gravou.
- Para a regra valer em toda sessão do projeto, use uma rule da raiz sem `paths:`. O `AGENTS.md` da raiz está no teto de 200 linhas.
