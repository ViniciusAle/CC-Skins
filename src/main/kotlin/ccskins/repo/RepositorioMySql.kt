package ccskins.repo

import ccskins.model.AcaoAuditoria
import ccskins.model.RegistroAuditoria
import ccskins.model.RegistroToken
import ccskins.model.SkinAplicada
import ccskins.model.StatusToken
import com.cobblecrashers.core.api.CrashersCoreApi
import com.cobblecrashers.core.db.SqlWork
import java.sql.Connection
import java.sql.SQLException
import java.util.UUID
import java.util.concurrent.CompletableFuture

/**
 * O CCSkins no MySQL do Core. Toda mudanca de estado e `UPDATE ... WHERE status IN (antes)` e vale so se `affected_rows == 1`;
 * as que mexem em duas tabelas rodam numa transacao (falha = rollback, nada muda). Datas sempre `NOW(3)` do banco.
 * Roda nas threads de banco do Core (`comBanco`), nunca na thread do servidor.
 * Sem teste automatizado: o contrato esta em `RepositorioContrato` (testado no falso); este vai ao servidor de teste.
 */
class RepositorioMySql : RepositorioSkins {
    private fun <T> banco(bloco: (Connection) -> T): CompletableFuture<T> = CrashersCoreApi.comBanco(SqlWork<T> { c -> bloco(c) })

    private fun <T> transacao(c: Connection, bloco: () -> T): T {
        val antes = c.autoCommit
        c.autoCommit = false
        try {
            val r = bloco()
            c.commit()
            return r
        } catch (e: Throwable) {
            runCatching { c.rollback() }
            throw e
        } finally {
            runCatching { c.autoCommit = antes }
        }
    }

    private fun Connection.atualizar(sql: String, vararg args: Any?): Int = prepareStatement(sql).use { ps ->
        args.forEachIndexed { i, a -> ps.setObject(i + 1, a) }
        ps.executeUpdate()
    }

    /** Cria as tabelas (idempotente). Chamado na subida do servidor. */
    fun criarEsquema(): CompletableFuture<Unit> = banco { c ->
        c.createStatement().use { st -> Esquema.COMANDOS.forEach { st.execute(it) } }
        // Bancos criados antes da API publica nao tem a coluna `species`; o CREATE IF NOT EXISTS nao a adiciona.
        val tem = c.prepareStatement("SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'ccskins_tokens' AND COLUMN_NAME = 'species'").use { ps ->
            ps.executeQuery().use { rs -> rs.next() && rs.getInt(1) > 0 }
        }
        if (!tem) c.createStatement().use { it.execute(Esquema.ADICIONAR_ESPECIE) }
    }

    private fun registrar(c: Connection, acao: AcaoAuditoria, servidor: String, ator: UUID?, uid: UUID?, pokemon: UUID?, skin: String?, detalhe: String) {
        c.atualizar(
            "INSERT INTO ccskins_audit (ts, server_id, actor_uuid, action, token_uid, pokemon_uuid, skin_id, detail) VALUES (NOW(3), ?, ?, ?, ?, ?, ?, ?)",
            servidor, ator?.toString(), acao.name, uid?.toString(), pokemon?.toString(), skin, detalhe.take(255),
        )
    }

    override fun emitirToken(uid: UUID, skinId: String, dono: UUID?, servidor: String, ator: UUID?, especie: String?): CompletableFuture<Boolean> = banco { c ->
        transacao(c) {
            val n = c.atualizar(
                "INSERT IGNORE INTO ccskins_tokens (uid, skin_id, owner_uuid, species, status, server_id, created_at, updated_at) VALUES (?, ?, ?, ?, 'UNUSED', ?, NOW(3), NOW(3))",
                uid.toString(), skinId, dono?.toString(), especie, servidor,
            )
            if (n == 1) registrar(c, AcaoAuditoria.EMITIDO, servidor, ator, uid, null, skinId, "")
            n == 1
        }
    }

    override fun buscarToken(uid: UUID): CompletableFuture<RegistroToken?> = banco { c ->
        c.prepareStatement("SELECT skin_id, owner_uuid, species, status FROM ccskins_tokens WHERE uid = ?").use { ps ->
            ps.setString(1, uid.toString())
            ps.executeQuery().use { rs ->
                if (rs.next()) RegistroToken(rs.getString(1), rs.getString(2)?.let { UUID.fromString(it) }, rs.getString(3), StatusToken.valueOf(rs.getString(4))) else null
            }
        }
    }

    override fun statusDoToken(uid: UUID): CompletableFuture<StatusToken?> = banco { c ->
        c.prepareStatement("SELECT status FROM ccskins_tokens WHERE uid = ?").use { ps ->
            ps.setString(1, uid.toString())
            ps.executeQuery().use { rs -> if (rs.next()) StatusToken.valueOf(rs.getString(1)) else null }
        }
    }

    override fun aplicar(aplicada: SkinAplicada): CompletableFuture<Boolean> = banco { c ->
        transacao(c) {
            val reservou = c.atualizar(
                "UPDATE ccskins_tokens SET status = 'APPLIED', owner_uuid = ?, updated_at = NOW(3) WHERE uid = ? AND status IN ('UNUSED', 'RETURNED')",
                aplicada.dono.toString(), aplicada.tokenUid.toString(),
            ) == 1
            if (!reservou) return@transacao false
            val gravou = try {
                c.atualizar(
                    "INSERT INTO ccskins_applied (pokemon_uuid, collection, skin_id, token_uid, owner_uuid, server_id, applied_at) VALUES (?, ?, ?, ?, ?, ?, NOW(3))",
                    aplicada.pokemon.toString(), aplicada.colecao, aplicada.skinId, aplicada.tokenUid.toString(), aplicada.dono.toString(), aplicada.servidor,
                ) == 1
            } catch (e: SQLException) {
                // Chave duplicada (Pokemon ja tem skin da colecao, ou token ja ligado): desfaz a reserva e recusa.
                c.rollback(); return@transacao false
            }
            if (!gravou) { c.rollback(); return@transacao false }
            registrar(c, AcaoAuditoria.APLICADO, aplicada.servidor, aplicada.dono, aplicada.tokenUid, aplicada.pokemon, aplicada.skinId, "")
            true
        }
    }

    override fun devolver(tokenUid: UUID, pokemon: UUID, dono: UUID, servidor: String): CompletableFuture<Boolean> = banco { c ->
        transacao(c) {
            val skin = c.prepareStatement("SELECT skin_id FROM ccskins_applied WHERE token_uid = ? AND pokemon_uuid = ?").use { ps ->
                ps.setString(1, tokenUid.toString()); ps.setString(2, pokemon.toString())
                ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
            } ?: return@transacao false
            val removeu = c.atualizar("DELETE FROM ccskins_applied WHERE token_uid = ? AND pokemon_uuid = ?", tokenUid.toString(), pokemon.toString()) == 1
            val voltou = removeu && c.atualizar(
                "UPDATE ccskins_tokens SET status = 'RETURNED', owner_uuid = ?, updated_at = NOW(3) WHERE uid = ? AND status = 'APPLIED'",
                dono.toString(), tokenUid.toString(),
            ) == 1
            if (!voltou) { c.rollback(); return@transacao false }
            registrar(c, AcaoAuditoria.REMOVIDO, servidor, dono, tokenUid, pokemon, skin, "")
            true
        }
    }

    override fun revogar(tokenUid: UUID, ator: UUID?, servidor: String): CompletableFuture<Boolean> = banco { c ->
        transacao(c) {
            val ok = c.atualizar(
                "UPDATE ccskins_tokens SET status = 'REVOKED', updated_at = NOW(3) WHERE uid = ? AND status IN ('UNUSED', 'RETURNED')", tokenUid.toString(),
            ) == 1
            if (ok) registrar(c, AcaoAuditoria.REVOGADO, servidor, ator, tokenUid, null, null, "")
            ok
        }
    }

    override fun skinsDoPokemon(pokemon: UUID): CompletableFuture<List<SkinAplicada>> = banco { c ->
        c.prepareStatement("SELECT pokemon_uuid, collection, skin_id, token_uid, owner_uuid, server_id FROM ccskins_applied WHERE pokemon_uuid = ?").use { ps ->
            ps.setString(1, pokemon.toString())
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(SkinAplicada(UUID.fromString(rs.getString(1)), rs.getString(2), rs.getString(3), UUID.fromString(rs.getString(4)), UUID.fromString(rs.getString(5)), rs.getString(6)))
                }
            }
        }
    }

    override fun auditar(acao: AcaoAuditoria, servidor: String, ator: UUID?, tokenUid: UUID?, pokemon: UUID?, skinId: String?, detalhe: String): CompletableFuture<Unit> =
        banco { c -> registrar(c, acao, servidor, ator, tokenUid, pokemon, skinId, detalhe) }

    override fun auditoria(tokenUid: UUID?, ator: UUID?, limite: Int): CompletableFuture<List<RegistroAuditoria>> = banco { c ->
        val filtros = buildList { if (tokenUid != null) add("token_uid = ?"); if (ator != null) add("actor_uuid = ?") }
        val onde = if (filtros.isEmpty()) "" else "WHERE " + filtros.joinToString(" AND ")
        c.prepareStatement("SELECT ts, server_id, actor_uuid, action, token_uid, pokemon_uuid, skin_id, detail FROM ccskins_audit $onde ORDER BY id DESC LIMIT ?").use { ps ->
            var i = 1
            if (tokenUid != null) ps.setString(i++, tokenUid.toString())
            if (ator != null) ps.setString(i++, ator.toString())
            ps.setInt(i, limite.coerceIn(1, 500))
            ps.executeQuery().use { rs ->
                buildList {
                    while (rs.next()) add(
                        RegistroAuditoria(
                            rs.getTimestamp(1).time, rs.getString(2), rs.getString(3)?.let(UUID::fromString), AcaoAuditoria.valueOf(rs.getString(4)),
                            rs.getString(5)?.let(UUID::fromString), rs.getString(6)?.let(UUID::fromString), rs.getString(7), rs.getString(8),
                        ),
                    )
                }
            }
        }
    }
}
