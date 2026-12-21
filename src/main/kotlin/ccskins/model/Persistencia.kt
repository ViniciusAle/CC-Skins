package ccskins.model

import java.util.UUID

/** Skin aplicada a um Pokemon (`ccskins_applied`). Chave: (pokemon, colecao). */
data class SkinAplicada(
    val pokemon: UUID,
    val colecao: String,
    val skinId: String,
    val tokenUid: UUID,
    val dono: UUID,
    val servidor: String,
)

enum class AcaoAuditoria { EMITIDO, APLICADO, REMOVIDO, REVOGADO, RECUSADO }

/** Linha de `ccskins_audit`. */
data class RegistroAuditoria(
    val ts: Long,
    val servidor: String,
    val ator: UUID?,
    val acao: AcaoAuditoria,
    val tokenUid: UUID?,
    val pokemon: UUID?,
    val skinId: String?,
    val detalhe: String,
)
