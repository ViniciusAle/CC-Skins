package ccskins.config

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** Le os JSON do config; campos ausentes usam o padrao e todo erro e listado com o nome do campo. */
object LeitorConfig {
    private val FORMATO_ITEM = Regex("^[a-z0-9_.-]+:[a-z0-9_./-]+$")

    /**
     * Itens que o Cobblemon 1.8.4 ja usa como cosmetico nativo (`data/cobblemon/cosmetic_items`, conferido pelos nomes dos arquivos;
     * as condicoes de item em si nao foram lidas, entao a lista e conservadora). Um token nesses itens seria engolido pelo slot nativo.
     */
    private val COLIDE_EXATO = setOf(
        "minecraft:paper", "minecraft:stick", "minecraft:bundle", "minecraft:chest", "minecraft:compass", "minecraft:shears",
        "minecraft:ender_pearl", "minecraft:composter", "minecraft:cocoa_beans", "minecraft:leather_helmet",
    )
    private val COLIDE_SUFIXO = listOf("_dye", "_ingot", "_log", "_leaves", "_concrete")

    fun itemColideComCosmeticoNativo(item: String): Boolean {
        val caminho = item.substringAfter(':')
        return item in COLIDE_EXATO || COLIDE_SUFIXO.any { caminho.endsWith(it) } || caminho.startsWith("golden_")
    }

    private fun raiz(texto: String): Pair<JsonObject?, List<String>> = try {
        val el = JsonParser.parseString(texto)
        if (el is JsonObject) el to emptyList() else null to listOf("o arquivo precisa ser um objeto JSON")
    } catch (e: Exception) {
        null to listOf("JSON invalido: ${e.message}")
    }

    fun lerConfig(texto: String): Resultado<ConfigSkins> {
        val (obj, falha) = raiz(texto)
        if (obj == null) return Resultado.Falha(falha)
        val p = ConfigSkins()
        val erros = mutableListOf<String>()

        var item = p.itemBase
        obj["itemBase"]?.let {
            val s = runCatching { it.asString }.getOrNull()?.trim()
            when {
                s == null || !FORMATO_ITEM.matches(s) -> erros += "itemBase: precisa ser um id como minecraft:amethyst_shard"
                itemColideComCosmeticoNativo(s) -> erros += "itemBase: $s colide com um cosmetico nativo do Cobblemon (o slot nativo engoliria o token); use outro item"
                else -> item = s
            }
        }
        var regra = p.regra
        obj["regra"]?.let {
            val s = runCatching { it.asString }.getOrNull()?.uppercase()
            val r = Regra.entries.firstOrNull { e -> e.name == s }
            if (r == null) erros += "regra: precisa ser CONSUMIVEL ou RETORNAVEL" else regra = r
        }
        var taxa = p.taxaRemocao
        obj["taxaRemocao"]?.let {
            val n = runCatching { it.asLong }.getOrNull()
            if (n == null || n < 0) erros += "taxaRemocao: precisa ser um inteiro >= 0" else taxa = n
        }
        var pack = p.oferecerResourcePack
        obj["oferecerResourcePack"]?.let {
            val b = runCatching { it.asBoolean }.getOrNull()
            if (b == null) erros += "oferecerResourcePack: precisa ser true ou false" else pack = b
        }
        return if (erros.isEmpty()) Resultado.Ok(ConfigSkins(item, regra, taxa, pack)) else Resultado.Falha(erros)
    }

    fun lerCatalogo(texto: String): Resultado<List<Skin>> {
        val (obj, falha) = raiz(texto)
        if (obj == null) return Resultado.Falha(falha)
        val erros = mutableListOf<String>()
        val lista = runCatching { obj["skins"]?.asJsonArray }.getOrNull()
        if (lista == null || lista.size() == 0) return Resultado.Falha(listOf("skins: precisa ser uma lista com pelo menos uma skin"))

        val skins = mutableListOf<Skin>()
        lista.forEachIndexed { i, el ->
            val o = el as? JsonObject
            if (o == null) { erros += "skins[$i]: precisa ser um objeto"; return@forEachIndexed }
            fun texto(campo: String) = o[campo]?.let { runCatching { it.asString }.getOrNull() }?.trim().orEmpty()
            val id = texto("id")
            val rot = "skins[$i]" + if (id.isNotEmpty()) " ($id)" else ""
            val antes = erros.size
            if (id.isEmpty()) erros += "$rot.id: obrigatorio"
            val colecao = texto("colecao"); if (colecao.isEmpty()) erros += "$rot.colecao: obrigatorio"
            val aspect = texto("aspect"); if (aspect.isEmpty()) erros += "$rot.aspect: obrigatorio"
            val nome = texto("nome"); if (nome.isEmpty()) erros += "$rot.nome: obrigatorio"
            val cmd = o["customModelData"]?.let { runCatching { it.asInt }.getOrNull() } ?: 0
            if (cmd < 1) erros += "$rot.customModelData: precisa ser um inteiro >= 1"
            val especies = runCatching { o["especies"]?.asJsonArray?.map { it.asString.trim().lowercase() }?.filter { it.isNotEmpty() }?.toSet() }.getOrNull().orEmpty()
            if (especies.isEmpty()) erros += "$rot.especies: precisa ser uma lista com pelo menos uma especie"
            val lore = runCatching { o["lore"]?.asJsonArray?.map { it.asString } }.getOrNull().orEmpty()
            if (erros.size == antes) skins += Skin(id, colecao, especies, cmd, aspect, nome, lore)
        }
        skins.groupBy { it.id }.filterValues { it.size > 1 }.keys.forEach { erros += "id repetido: $it" }
        skins.groupBy { it.customModelData }.filterValues { it.size > 1 }.keys.forEach { erros += "customModelData repetido: $it" }
        return if (erros.isEmpty()) Resultado.Ok(skins) else Resultado.Falha(erros)
    }
}
