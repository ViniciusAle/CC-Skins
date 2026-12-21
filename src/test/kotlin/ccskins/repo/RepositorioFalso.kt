package ccskins.repo

import ccskins.model.AcaoAuditoria
import ccskins.model.RegistroAuditoria
import ccskins.model.RegistroToken
import ccskins.model.SkinAplicada
import ccskins.model.StatusToken
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CompletableFuture.completedFuture

/** Repositorio em memoria com a mesma semantica condicional do MySQL (cada operacao e atomica sob o lock). */
class RepositorioFalso(private val relogio: () -> Long = { System.currentTimeMillis() }) : RepositorioSkins {
    private class Tok(var skinId: String, var status: StatusToken, var dono: UUID?, val especie: String?)

    private val lock = Any()
    private val tokens = HashMap<UUID, Tok>()
    private val aplicadas = ArrayList<SkinAplicada>()
    private val log = ArrayList<RegistroAuditoria>()
    private var tick = 0L

    private fun reg(acao: AcaoAuditoria, srv: String, ator: UUID?, uid: UUID?, pk: UUID?, skin: String?, det: String = "") {
        // `tick` garante ordem estavel mesmo com o relogio igual.
        log += RegistroAuditoria(relogio() * 1000 + (tick++ % 1000), srv, ator, acao, uid, pk, skin, det)
    }

    override fun emitirToken(uid: UUID, skinId: String, dono: UUID?, servidor: String, ator: UUID?, especie: String?): CompletableFuture<Boolean> = synchronized(lock) {
        if (uid in tokens) return completedFuture(false)
        tokens[uid] = Tok(skinId, StatusToken.UNUSED, dono, especie)
        reg(AcaoAuditoria.EMITIDO, servidor, ator, uid, null, skinId)
        completedFuture(true)
    }

    override fun buscarToken(uid: UUID) = synchronized(lock) { completedFuture(tokens[uid]?.let { RegistroToken(it.skinId, it.dono, it.especie, it.status) }) }

    override fun statusDoToken(uid: UUID) = synchronized(lock) { completedFuture(tokens[uid]?.status) }

    override fun aplicar(aplicada: SkinAplicada): CompletableFuture<Boolean> = synchronized(lock) {
        val t = tokens[aplicada.tokenUid]
        if (t == null || (t.status != StatusToken.UNUSED && t.status != StatusToken.RETURNED)) return completedFuture(false)
        if (aplicadas.any { it.pokemon == aplicada.pokemon && it.colecao == aplicada.colecao }) return completedFuture(false)
        t.status = StatusToken.APPLIED; t.dono = aplicada.dono
        aplicadas += aplicada
        reg(AcaoAuditoria.APLICADO, aplicada.servidor, aplicada.dono, aplicada.tokenUid, aplicada.pokemon, aplicada.skinId)
        completedFuture(true)
    }

    override fun devolver(tokenUid: UUID, pokemon: UUID, dono: UUID, servidor: String): CompletableFuture<Boolean> = synchronized(lock) {
        val t = tokens[tokenUid]
        val linha = aplicadas.firstOrNull { it.tokenUid == tokenUid && it.pokemon == pokemon }
        if (t == null || t.status != StatusToken.APPLIED || linha == null) return completedFuture(false)
        aplicadas.remove(linha); t.status = StatusToken.RETURNED; t.dono = dono
        reg(AcaoAuditoria.REMOVIDO, servidor, dono, tokenUid, pokemon, linha.skinId)
        completedFuture(true)
    }

    override fun revogar(tokenUid: UUID, ator: UUID?, servidor: String): CompletableFuture<Boolean> = synchronized(lock) {
        val t = tokens[tokenUid]
        if (t == null || (t.status != StatusToken.UNUSED && t.status != StatusToken.RETURNED)) return completedFuture(false)
        t.status = StatusToken.REVOKED
        reg(AcaoAuditoria.REVOGADO, servidor, ator, tokenUid, null, t.skinId)
        completedFuture(true)
    }

    override fun skinsDoPokemon(pokemon: UUID) = synchronized(lock) { completedFuture(aplicadas.filter { it.pokemon == pokemon }) }

    override fun auditar(acao: AcaoAuditoria, servidor: String, ator: UUID?, tokenUid: UUID?, pokemon: UUID?, skinId: String?, detalhe: String) =
        synchronized(lock) { reg(acao, servidor, ator, tokenUid, pokemon, skinId, detalhe); completedFuture(Unit) }

    override fun auditoria(tokenUid: UUID?, ator: UUID?, limite: Int) = synchronized(lock) {
        completedFuture(log.filter { (tokenUid == null || it.tokenUid == tokenUid) && (ator == null || it.ator == ator) }.sortedByDescending { it.ts }.take(limite))
    }
}
