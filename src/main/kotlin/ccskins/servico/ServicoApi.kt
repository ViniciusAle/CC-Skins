package ccskins.servico

import ccskins.api.EmissaoSkin
import ccskins.config.Skin
import ccskins.model.StatusToken
import ccskins.repo.RepositorioSkins
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletableFuture.completedFuture

/** O que falta para montar o item de um token livre. */
data class DadosParaStack(val skin: Skin, val especie: String, val uid: UUID)

/**
 * Logica da API publica (`ccskins.api.SkinsApi`), sem tocar em Minecraft.
 * `emitir` e idempotente por `uid`: o banco tem a chave primaria no `uid`, entao dois pedidos iguais (mesmo em dois realms)
 * nunca criam duas linhas; o segundo le a linha e compara skin/dono/especie.
 */
class ServicoApi(
    private val repo: RepositorioSkins,
    private val catalogo: () -> List<Skin>,
    private val servidor: String,
    private val bancoDisponivel: () -> Boolean,
    limiteCache: Int = 20_000,
) {
    /** Tokens ja conhecidos como livres, para montar o item sem tocar no banco (thread do servidor). LRU limitado. */
    private val cache = object : LinkedHashMap<UUID, DadosParaStack>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<UUID, DadosParaStack>?) = size > limiteCache
    }

    private fun guardar(d: DadosParaStack) = synchronized(cache) { cache[d.uid] = d }

    /** So le memoria: nunca faz I/O. Null se o token nao foi emitido/preparado neste processo. */
    fun dadosEmCache(uid: UUID): DadosParaStack? = synchronized(cache) { cache[uid] }

    /** Carrega do banco para o cache (token livre). True se ficou pronto. */
    fun preparar(uid: UUID): CompletableFuture<Boolean> = dadosParaStack(uid).thenApply { it != null }

    private fun skin(id: String): Skin? = catalogo().firstOrNull { it.id == id }

    fun existe(skinId: String): Boolean = skin(skinId) != null
    fun especiesDe(skinId: String): List<String> = skin(skinId)?.especies?.toList() ?: emptyList()
    fun nomeDe(skinId: String): String = skin(skinId)?.nome ?: skinId

    private fun erro(m: String): CompletableFuture<EmissaoSkin> = completedFuture(EmissaoSkin.Erro(m))

    fun emitir(uid: UUID, skinId: String, dono: UUID, especie: String?): CompletableFuture<EmissaoSkin> {
        val skin = skin(skinId) ?: return erro("skin desconhecida: $skinId")
        val esp = especie?.lowercase() ?: skin.especies.first()
        if (esp !in skin.especies) return erro("especie $esp nao serve para ${skin.id} (${skin.especies.joinToString()})")
        if (!bancoDisponivel()) return erro("servico indisponivel agora (banco fora do ar); nada foi emitido")
        return repo.emitirToken(uid, skin.id, dono, servidor, null, esp).thenCompose { criou ->
            if (criou) completedFuture<EmissaoSkin>(EmissaoSkin.Ok(uid, skin.id, dono, esp, false)).also { guardar(DadosParaStack(skin, esp, uid)) }
            else repo.buscarToken(uid).thenApply { r ->
                val conf = r != null && r.skinId == skin.id && r.dono == dono && (r.especie ?: skin.especies.first()) == esp
                if (conf) EmissaoSkin.Ok(uid, skin.id, dono, esp, true).also { if (r.status.livre()) guardar(DadosParaStack(skin, esp, uid)) }
                else EmissaoSkin.Erro("uid $uid ja foi usado em outro token (outra skin, dono ou especie)")
            }
        }.exceptionally { EmissaoSkin.Erro("falha ao registrar no banco; nada foi entregue") }
    }

    /** Dados do token se ele existe e esta livre (`UNUSED`/`RETURNED`); null caso contrario (inclui banco fora do ar). */
    fun dadosParaStack(uid: UUID): CompletableFuture<DadosParaStack?> {
        if (!bancoDisponivel()) return completedFuture(null)
        return repo.buscarToken(uid).thenApply { r ->
            val skin = r?.let { skin(it.skinId) }
            if (r == null || skin == null || !r.status.livre()) null
            else DadosParaStack(skin, r.especie ?: skin.especies.first(), uid).also { guardar(it) }
        }.exceptionally { null }
    }
}

private fun StatusToken.livre() = this == StatusToken.UNUSED || this == StatusToken.RETURNED
