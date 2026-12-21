package ccskins.model

import java.util.UUID

/** O que o `custom_data.cc_skin` de um token guarda. `uid` e a chave anti-dupe (uma por token emitido). */
data class DadosToken(
    val id: String,
    val species: String,
    val collection: String,
    val uid: UUID?,
    val customModelData: Int,
)

/** Estado do token no banco (`ccskins_tokens.status`). */
enum class StatusToken { UNUSED, APPLIED, RETURNED, REVOKED }

/** Fatos sobre o Pokemon que o validador precisa (o adaptador real os le do Cobblemon). */
data class InfoPokemon(
    val especie: String,
    val dono: UUID?,
    val noPartyOuPc: Boolean,
    val emBatalha: Boolean,
    val anunciadoNoGts: Boolean,
    /** Aspects forcados que o Pokemon ja tem (para saber se ja tem skin da mesma colecao). */
    val aspectsForcados: Set<String>,
)

/** Linha de `ccskins_tokens` como a API a le. `especie` e null em tokens emitidos antes de a coluna existir. */
data class RegistroToken(val skinId: String, val dono: UUID?, val especie: String?, val status: StatusToken)
