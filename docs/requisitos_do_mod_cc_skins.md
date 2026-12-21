# Planejamento & Requisitos: CC Skins (Sistema de Tokens de Cosméticos)

**Versão:** 1.0 (Rascunho de Arquitetura)  
**Stack:** Minecraft 1.21.1 (NeoForge) | Cobblemon | Multi-Realm (Crashers Core)  
**Foco:** Server-side (núcleo) + Resource Pack (texturas dos tokens e modelos/aspectos) + Leveza (PC fraco / PojavLauncher).

---

## 1. Visão Geral da Arquitetura

Para manter a rede organizada e sem inflar o client dos jogadores:
* **Mod `CC Skins` (Server-Side):** Contém o núcleo da lógica — validação dos tokens, aplicação/remoção da skin no slot de cosmético do Pokémon, verificação de espécie compatível e persistência de dados sincronizada via **Crashers Core** (evitando duplicação de tokens ao trocar de realm).
* **Itens/Tokens (Vanilla + Custom Data / Resource Pack):** Em vez de registrar dezenas de novos itens pesados no código, usamos um **item base** (ex: `minecraft:amethyst_shard` ou item genérico do `CC Cliente`; **não** use `minecraft:paper`: o Cobblemon já tem cosmético nativo de papel para o Pikachu, ver `verificacao-cobblemon-1.8.4.md`) com **Data Components** (1.21.1):
  * `minecraft:custom_data` (guardando `cc_skin_id`, `pokemon_species`, `collection`, etc.).
  * `minecraft:custom_model_data` (inteiro) apontando para a textura específica na **Resource Pack**. *(Correção: no 1.21.1 não existe o componente `item_model`; ele só aparece a partir do 1.21.2. Usamos só o `custom_model_data` inteiro.)*
* **Visual do Pokémon:** Aplicação via **Aspects / Resource Pack do Cobblemon** (usando o sistema nativo de *resolvers* / *aspects* ou o recurso de cosmético já existente no ecossistema do Cobblemon).

---

## 2. Especificações de Arte (Pixel Art dos Tokens)

Para gerar a pixel art dos itens de token no Minecraft:
* **Tamanho Padrão (Recomendado):** `16x16` pixels (`.png`, fundo transparente). É o padrão nativo do Minecraft, fica super nítido na UI e tem impacto zero de memória para quem joga no PojavLauncher/PC fraco.
* **Alternativa Detalhada:** `32x32` pixels (`.png`, fundo transparente). Use apenas se o ícone da skin precisar de muitos detalhes faciais/roupas para diferenciar um token do outro.
* **Dica de Padronização:** Criar uma **moldura/borda padrão** para a coleção *"Servindo com Amor"* (ex: borda dourada/rosa com detalhes de coração ou fita) e desenhar apenas o mini-ícone do Pokémon/temática no centro.

---

## 3. Fluxo de Funcionamento (In-Game)

1. **Obtenção do Token:** O jogador recebe o token (via loja, caixa, evento, passe ou GTS).
2. **Estrutura do Item (Exemplo em 1.21.1):**
   * Item base: `amethyst_shard` (ou item base do `CC Cliente`; `paper` colide com o cosmético nativo do Cobblemon).
   * `custom_data`: `{cc_skin: {id: "servindo_amor_<nome>", species: "<especie>", collection: "servindo_com_amor"}}`
   * `custom_model_data`: inteiro único por skin (ex: `1001`, `1002`, `1003`...).
   * `lore`: Exibe nome da skin, coleção (*Servindo com Amor*), Pokémon compatível e instrução de uso.
3. **Aplicação no Slot de Cosmético:**
   * O jogador abre o menu/slot de cosmético do Pokémon desejado.
   * Coloca o token no slot correspondente.
   * O servidor (`CC Skins`) valida:
     1. Se o item é um token válido (via `custom_data`).
     2. Se a espécie do Pokémon bate com a skin do token.
     3. Se o jogador é o dono legítimo do Pokémon.
   * **Efeito:** O servidor aplica o *aspect* / estado visual da skin no Pokémon, atualiza os dados na party/PC e sincroniza com o **Crashers Core**.
4. **Remoção / Troca de Skin (Definir Regra):**
   * *Opção A (Consumível):* Ao aplicar, o token é consumido e a skin fica vinculada ao Pokémon permanentemente (ou desbloqueada na conta).
   * *Opção B (Equipável/Retornável):* O token fica preso no slot de cosmético e pode ser removido de volta para o inventário (exige trava anti-dupe forte no **Crashers Core**).

---

## 4. Lote de Teste: Coleção "Servindo com Amor" (CrashersMOBA)

Para iniciarmos o desenvolvimento e os testes com **1 token para cada skin**, precisamos levantar a lista exata das skins dessa coleção no **CrashersMOBA**.

### ⚠️ Solicitação / Checklist para a Equipe
Por favor, preencha ou informe abaixo **quais skins existem na coleção "Servindo com Amor"** no `crashersmoba`:

| # | Pokémon / Herói | Nome da Skin | ID do Aspect/Modelo no MOBA | ID do Token (`cc_skin_id`) | CustomModelData | Status Pixel Art (16x16) |
|---|---|---|---|---|---|---|
| 1 | Gligar, Gliscor (herói Gárgula) | Gárgula Amor | aspect `servindocomamor` (`gargula_amor`) | `sca_01` | `2001` | [ ] Pendente |
| 2 | Mawile (herói Mandíbula) | Mandíbula Amor | aspect `servindocomamor` (`mandibula_amor`) | `sca_02` | `2002` | [ ] Pendente |
| 3 | Cherubi, Cherrim solar (herói Sakura) | Sakura Amor | aspect `servindocomamor` (`sakura_amor`) | `sca_03` | `2003` | [ ] Pendente |
| 4 | Sneasel Hisui, Sneasler (herói Tox); também Sneasel e Weavile | Tox Amor | aspect `servindocomamor` (`tox_amor`) | `sca_04` | `2004` | [ ] Pendente |

> **Pergunta-chave para o time do MOBA:** Quantas skins no total pertencem à linha *"Servindo com Amor"* e quais são os respectivos Pokémon/modelos `.geo.json` e texturas `.png` já prontos para reaproveitarmos?

---

## 5. Integração com Outros Mods da Rede

* **Crashers Core:**
  * Salvar histórico/auditoria de uso de tokens (evitar dupe se o servidor cair ou jogador trocar de realm).
  * Se for *equipável*, garantir transação atômica ao remover/inserir o item no slot.
* **CC Economy:**
  * Futuro: permitir venda direta de tokens ou cobrança de taxa para remover uma skin aplicada.
* **CC GTS:**
  * Permitir que o jogador venda tokens no mercado de **Itens** (exibindo corretamente o nome e lore customizados) e que Pokémon com skin exibam a tag da skin no tooltip do **GTS Pokémon**.

> **Levantamento (2026-12-21):** em `%APPDATA%\PrismLauncher\instances\Craftmoba\minecraft\cobblecrashers_wiki\skins\` há exatamente 4 arquivos `*_amor.png` (gargula, mandibula, sakura, tox); as demais são `_shiny`, `_cosmica`, `faisca_*`. Os heróis são do CrashersMOBA; a espécie e o aspect saíram do repositório `GitHub\pokelol` (`docs/skins/README.md` e `economy/Skins.java`). As 4 compartilham o mesmo aspect `servindocomamor`; Raridades no MOBA: Sakura e Gárgula RARE, Tox e Mandíbula EPIC.
