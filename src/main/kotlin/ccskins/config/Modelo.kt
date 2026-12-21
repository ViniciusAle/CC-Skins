package ccskins.config

/** Regra do token (decisao do dono: B). */
enum class Regra { CONSUMIVEL, RETORNAVEL }

/** Configuracao geral (`config/ccskins/ccskins.json`). */
data class ConfigSkins(
    val itemBase: String = "minecraft:amethyst_shard",
    val regra: Regra = Regra.RETORNAVEL,
    /** Taxa para remover a skin (0 = de graca, decisao do dono). So vira cobranca quando o Eco entrar. */
    val taxaRemocao: Long = 0,
    val oferecerResourcePack: Boolean = false,
)

/** Uma skin do catalogo (`config/ccskins/skins.json`). */
data class Skin(
    val id: String,
    val colecao: String,
    val especies: Set<String>,
    val customModelData: Int,
    /** Aspect do Cobblemon que vai em `forcedAspects` (ex.: `servindocomamor`); varias skins podem compartilhar. */
    val aspect: String,
    val nome: String,
    val lore: List<String> = emptyList(),
)

sealed class Resultado<out T> {
    data class Ok<T>(val valor: T) : Resultado<T>()
    data class Falha(val erros: List<String>) : Resultado<Nothing>()
}
