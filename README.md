# aFarm

Plugin de sistema de farm evolutivo para **Paper 1.21+**, construído no estilo visual do **aCore** (Small Caps + degradês MiniMessage). Possui ferramentas evolutivas (Enxada ↔ Machado), sementes e drops customizados, crescimento equilibrado, livros de encantamento, boosters globais, ranking e suporte a **PlaceholderAPI**.

---

## Funcionalidades

- **Ferramenta de Farm evolutiva:**
  - Alterna entre **Enxada** e **Machado** com `Shift + Botão Direito`.
  - Evolui por níveis (`levels` no `config.yml`) aumentando a **Fortuna** (valor direto: Fortuna 5 = 5 itens por colheita; dobro na cana dupla).
  - Nome exibe o contador de plantações quebradas (`Enxada de Farm [0]`) e a lore mostra **Nível**, **Fortuna**, **Encantamentos** e **barra de progresso de EXP**.
  - Feedback em tempo real na **action bar** (`+XP | exp/needExp | +drops`) e **Level Up** com som, partículas, título e mensagem no chat.
- **Livros de encantamento aplicáveis (drag-and-drop no inventário):**
  - `area` (I–II): colhe em **3x3** ou **5x5** ao redor do bloco quebrado.
  - `velocidade` (I–III): aplica **Pressa (Haste)** e **Velocidade (Speed)** enquanto segura a ferramenta.
  - `xp` (I–V): **+25% de XP** por nível na evolução da ferramenta.
  - `dobro` (I–V): **+10% de chance** por nível de dobrar os drops da colheita.
- **8 plantações com sementes e itens customizados:**
  - `trigo`, `batata`, `cenoura`, `fungo`, `abobora`, `melancia`, `cana` e `cacau`.
  - Replantio automático ao colher e recuperação da semente especial ao quebrar segurando `Shift`.
  - Cada cultura dropa um item customizado com cor degradê própria e tag PDC **`afarm:crop_item`** para integração com `aCompactar` e `aSell`.
  - Proteção contra pisotear terra arada (`FARMLAND`), quebrar solo abaixo da plantação e quebrar tronco com cacau.
- **Crescimento acelerado equilibrado (30s–60s):**
  - Fila leve verificada a cada 1 segundo (sem varrer chunks e ignorando chunks descarregados), configurável em `options.growth`.
- **Booster global (`/afarm booster`):** multiplica drops, XP ou ambos para todo o servidor por tempo determinado.
- **Ranking (`/farmtop`) e PlaceholderAPI:** Top 10 farmers salvo em `stats.yml`.

---

## Requisitos

- **Java:** 21+
- **Servidor:** Paper 1.21+
- **Opcional:** [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/) (`softdepend`)
- **Integrável com:** `aCompactar` e `aSell`

---

## Comandos e Permissões

| Comando | Aliases | Uso | Permissão | Descrição |
| :--- | :--- | :--- | :--- | :--- |
| `/afarm` | `/gf` | `/afarm reload` | `afarm.admin` | Recarrega `config.yml`, `messages.yml`, plantações, crescimento e níveis. |
| `/afarm booster` | `/gf booster` | `/afarm booster <drops\|xp\|tudo\|stop> [mult] [min]` | `afarm.admin` | Ativa ou encerra um booster global de farm. |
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

```bash
mvn clean package
```

O JAR gerado ficará em `target/aFarm.jar`.

---

## Estrutura do Projeto

```text
src/main/java/com/afarm/
├── AFarm.java                  # Classe principal
├── command/                    # BaseCommand e CommandManager
├── commands/FarmCommands.java  # Comandos e TabCompleters
├── enums/FarmEnchant.java      # Encantamentos da ferramenta
├── listener/FarmListener.java  # Plantio, colheita, área, livros e troca de ferramenta
├── manager/                    # Config, Crop, CropGrowth, Tool, Booster, Stats
├── placeholders/               # Expansão do PlaceholderAPI
└── utils/TextUtil.java         # Small Caps + MiniMessage + Hex/Legado
```
