package ccskins.servico

import ccskins.config.Skin
import ccskins.model.RegistroAuditoria
import ccskins.repo.RepositorioSkins
import java.time.Instant
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletableFuture.completedFuture

sealed class ResultadoEmissao {
    data class Ok(val skin: Skin, val especie: String, val uids: List<UUID>) : ResultadoEmissao()
    data class Erro(val mensagem: String) : ResultadoEmissao()
}

/**
 * Operacoes de administracao: emitir tokens (registra no banco; quem chama entrega o item), revogar e auditoria.
 * Nao toca em Minecraft. Chamar da thread do servidor; as respostas voltam nas threads de banco (o comando salta para a do servidor).
 */
class ServicoAdmin(
    private val repo: RepositorioSkins,
    private val catalogo: () -> List<Skin>,
    private val servidor: String,
    private val bancoDisponivel: () -> Boolean,
) {
    companion object {
        const val LIMITE_EMISSAO = 16

        fun formatar(r: RegistroAuditoria): String {
            val hora = Instant.ofEpochMilli(r.ts).toString().replace('T', ' ').substringBefore('.').removeSuffix("Z")
            val token = r.tokenUid?.toString()?.take(8) ?: "-"
            val detalhe = if (r.detalhe.isNotBlank()) " (${r.detalhe})" else ""
            return "$hora ${r.acao} skin=${r.skinId ?: "-"} token=$token pokemon=${r.pokemon?.toString()?.take(8) ?: "-"} ator=${r.ator?.toString()?.take(8) ?: "-"} [${r.servidor}]$detalhe"
        }
    }

    private fun erro(m: String): CompletableFuture<ResultadoEmissao> = completedFuture(ResultadoEmissao.Erro(m))

    fun emitir(ator: UUID?, skinId: String, quantidade: Int, dono: UUID?, especie: String?): CompletableFuture<ResultadoEmissao> {
        if (quantidade !in 1..LIMITE_EMISSAO) return erro("quantidade: precisa estar entre 1 e $LIMITE_EMISSAO")
        val skin = catalogo().firstOrNull { it.id == skinId } ?: return erro("skin desconhecida: $skinId")
        val esp = (especie?.lowercase() ?: skin.especies.first())
        if (esp !in skin.especies) return erro("especie $esp nao serve para ${skin.id} (${skin.especies.joinToString()})")
        if (!bancoDisponivel()) return erro("servico indisponivel agora (banco fora do ar); nada foi emitido")
        val uids = List(quantidade) { UUID.randomUUID() }
        // Registra todos no banco; o item so e entregue se o registro deu certo (token sem registro e invalido).
        val feitos = uids.map { repo.emitirToken(it, skin.id, dono, servidor, ator, esp) }
        return CompletableFuture.allOf(*feitos.toTypedArray()).handle { _, e ->
            if (e != null || feitos.any { !it.get() }) ResultadoEmissao.Erro("falha ao registrar no banco; nada foi entregue") as ResultadoEmissao
            else ResultadoEmissao.Ok(skin, esp, uids)
        }
    }

    fun revogar(ator: UUID?, tokenUid: UUID): CompletableFuture<Boolean> =
        if (!bancoDisponivel()) completedFuture(false) else repo.revogar(tokenUid, ator, servidor).exceptionally { false }

    fun auditoria(tokenUid: UUID?, ator: UUID?, limite: Int): CompletableFuture<List<String>> =
        repo.auditoria(tokenUid, ator, limite).thenApply { l -> l.map { formatar(it) } }
}
