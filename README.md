# aFarm

Plugin de sistema de farm evolutivo para **Paper 1.21+**, construído no estilo visual do **aCore** (Small Caps + degradês MiniMessage). Possui ferramentas evolutivas (Enxada ↔ Machado), menu de encantamentos integrado ao **aEconomy**, livros de encantamento, sementes e drops customizados, crescimento equilibrado, itens de Booster com **BossBar**, ranking integrado ao `/tops` e suporte a **PlaceholderAPI**.

---

## Funcionalidades

- **Ferramenta de Farm evolutiva (inquebrável):**
  - **Botão Direito (sem Shift):** abre o **Menu da Ferramenta** (Encantamentos via `aEconomy` + botão **Skins da Ferramenta**).
  - **Shift + Botão Direito:** alterna entre **Enxada** e **Machado** (o Machado já vem com **Eficiência X oculta**, quebrando melancia e abóbora sem delay e sem exibir o encantamento na lore).
  - **Sistema de Skins customizáveis (`skins.list` no `config.yml`):** começa na skin padrão **Madeira (`1x`)**, com progressão (`pedra 1.5x`, `ferro 2x`, `ouro 2.5x`, `diamante 3x`, `netherite 3.5x`) e suporte a criar quantas skins novas quiser (com `bonus`, degradê próprio e `custom-model-data`).
  - Skins são entregues como item via `/afarm skin give`, desbloqueadas por drag-and-drop na ferramenta e trocáveis no **Menu de Skins**.
  - Evolui por níveis (`levels` no `config.yml`) aumentando a **Fortuna** (valor direto: Fortuna 5 = 5 itens por colheita; dobro na cana dupla).
  - Nome exibe o contador de plantações quebradas (`Enxada de Farm [0]`) e a lore mostra **Nível**, **Fortuna**, **Encantamentos** e **barra de progresso de EXP**.
  - Action bar em tempo real na colheita e **Level Up** com som, partículas, título e mensagem no chat.
- **Encantamentos da ferramenta (menu ou livros drag-and-drop):**
  - `area` (I–II): colhe em **3x3** ou **5x5** ao redor do bloco quebrado (inclusive culturas diferentes lado a lado), somando todos os blocos quebrados, drops e EXP.
  - `velocidade` (I–III): aplica **Pressa (Haste)** e **Velocidade (Speed)** enquanto segura a ferramenta.
  - `xp` (I–V): **+25% de XP** por nível na evolução da ferramenta.
  - `dobro` (I–V): **+10% de chance** por nível de dobrar os drops da colheita.
- **8 plantações com sementes e itens customizados:**
  - `trigo`, `batata`, `cenoura`, `fungo`, `abobora`, `melancia`, `cana` e `cacau`.
  - Replantio automático ao colher e recuperação da semente especial ao quebrar segurando `Shift`.
  - Cada cultura dropa um item customizado com cor degradê própria e tag PDC **`afarm:crop_item`** para integração com [aCompactar](https://github.com/airton-web/aCompactar) e [aSell](https://github.com/airton-web/aSell).
  - Proteção contra pisotear terra arada (`FARMLAND`), quebrar solo abaixo da plantação, quebrar caules ligados (`ATTACHED_*_STEM`), quebrar tronco com cacau e bypass de plantio em blocos alternativos da 1.21.
- **Crescimento acelerado equilibrado (30s–60s):**
  - Fila leve verificada a cada 1 segundo (sem varrer chunks, ignorando chunks descarregados e limitando cana a 3 blocos de altura), configurável em `options.growth`.
- **Boosters globais + Item ativável + BossBar:**
  - Ative via comando ou entregue o item (`NETHER_STAR`) com `/afarm booster give`; clique direito ativa o booster global (bloqueando se já houver um ativo para evitar desperdício).
  - Exibe uma **BossBar** com cor por tipo, barra de progresso e tempo restante (`mm:ss`) para todos os jogadores (inclusive quem entra durante o booster).
- **Ranking (`/farmtop`), `/tops` do `aEconomy` e PlaceholderAPI:**
  - Top 10 farmers salvo em `stats.yml` e registrado automaticamente no menu `/tops` do [aEconomy](https://github.com/airton-web/aEconomy) via `ExternalTopProvider`.
- **Mensagens 100% customizáveis (`messages.yml`):** todos os textos de chat, menu de encantamentos, item de booster e BossBar vêm do `messages.yml` (com merge automático de defaults).

---

## Requisitos

- **Java:** 21+
- **Servidor:** Paper 1.21+
- **Opcional (`softdepend`):** [aEconomy](https://github.com/airton-web/aEconomy) (menu de encantamentos e Farm Top no `/tops`) e [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/)
- **Integrável com:** [aCompactar](https://github.com/airton-web/aCompactar) e [aSell](https://github.com/airton-web/aSell)

---

## Comandos e Permissões

| Comando | Aliases | Uso | Permissão | Descrição |
| :--- | :--- | :--- | :--- | :--- |
| `/afarm` | `/gf` | `/afarm reload` | `afarm.admin` | Recarrega `config.yml`, `messages.yml`, plantações, crescimento, níveis e preços de encantamentos. |
| `/afarm booster` | `/gf booster` | `/afarm booster <drops\|xp\|tudo\|stop> [mult] [min]` | `afarm.admin` | Ativa ou encerra um booster global de farm. |
| `/afarm booster give` | `/gf booster give` | `/afarm booster give <jogador> <drops\|xp\|tudo> <mult> <min> [qtd]` | `afarm.admin` | Entrega o item ativável de Booster (`NETHER_STAR`). |
| `/afarm skin` | `/gf skin` | `/afarm skin <jogador> <skin>` | `afarm.admin` | Desbloqueia e aplica uma skin diretamente na ferramenta do jogador. |
| `/afarm skin give` | `/gf skin give` | `/afarm skin give <jogador> <skin> [qtd]` | `afarm.admin` | Entrega o item de Skin (drag-and-drop na ferramenta para desbloquear). |
| `/enxada` | `/ferramenta` | `/enxada [jogador]` | `afarm.admin` | Entrega uma Ferramenta de Farm. |
| `/crop` | — | `/crop <jogador> <semente> <quantia>` | `afarm.admin` | Entrega sementes customizadas. |
| `/enchantfarm` | — | `/enchantfarm <jogador> <area\|velocidade\|xp\|dobro> <nivel> [quantia]` | `afarm.admin` | Entrega livros de encantamento aplicáveis na ferramenta. |
| `/farmtop` | — | `/farmtop` | `afarm.farmtop` | Exibe o Top 10 jogadores com mais plantações colhidas. |

### Permissões de plantação
- `afarm.farm.*` *(padrão `op`)* — libera todas as culturas.
- Individuais *(padrão `false`)*: `afarm.farm.trigo`, `afarm.farm.batata`, `afarm.farm.cenoura`, `afarm.farm.fungo`, `afarm.farm.abobora`, `afarm.farm.melancia`, `afarm.farm.cana`, `afarm.farm.cacau`.

---

## Placeholders (PlaceholderAPI)

| Placeholder | Retorno |
| :--- | :--- |
| `%afarm_blocks%` | Total de plantações colhidas pelo jogador. |
| `%afarm_rank%` | Posição do jogador no `/farmtop`. |
| `%afarm_booster%` | Booster global ativo (ex.: `2x Drops (12m 30s)`) ou `Nenhum`. |

---

## Integração via PDC (para outros plugins)

Os itens colhidos gravam a chave **`afarm:crop_item`** (`PersistentDataType.STRING`) no `PersistentDataContainer`:

```java
NamespacedKey key = new NamespacedKey("afarm", "crop_item");
String cropId = item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.STRING);
// Valores: "trigo", "batata", "cenoura", "fungo", "abobora", "melancia", "cana", "cacau"
```

---

## Como compilar

Instale o `aEconomy` no repositório Maven local (`mvn clean install` no projeto `aEconomy`) e execute:

```bash
mvn clean package
```

O JAR gerado ficará em `target/aFarm.jar`.

---

## Estrutura do Projeto

```text
src/main/java/com/afarm/
├── AFarm.java                  # Classe principal e hooks (aEconomy, PAPI)
├── command/                    # BaseCommand e CommandManager
├── commands/FarmCommands.java  # Comandos e TabCompleters
├── enums/                      # FarmEnchant e ToolSkin (dinâmico via config)
├── hook/FarmTopHook.java       # Integração do Farm Top no /tops do aEconomy
├── listener/FarmListener.java  # Plantio, colheita, área, livros, skins, booster e troca de ferramenta
├── manager/                    # Config, Crop, CropGrowth, Tool, Booster (+BossBar), Stats
├── menu/                       # ToolEnchantMenu e ToolSkinMenu
├── placeholders/               # Expansão do PlaceholderAPI
└── utils/TextUtil.java         # Small Caps + MiniMessage + Hex/Legado
```
