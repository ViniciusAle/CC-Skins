package ccskins.command

import ccskins.config.Skin
import ccskins.servico.PortasSkins
import ccskins.servico.ResultadoEmissao
import ccskins.servico.ServicoAdmin
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.context.CommandContext
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.commands.arguments.EntityArgument
import net.minecraft.commands.arguments.GameProfileArgument
import net.minecraft.network.chat.Component
import java.util.UUID

/** O que o `/ccskins` precisa do mod em execucao (nulo antes de o servidor iniciar ou se o banco esta fora). */
interface ApoioAdmin {
    val servico: ServicoAdmin
    val portas: PortasSkins
    fun catalogo(): List<Skin>
    fun recarregarConfig(): List<String>
}

/** `/ccskins ...` (admin, op 3): dar, revogar, auditoria, listar e recarregar. */
class ComandoAdmin(private val apoio: () -> ApoioAdmin?) {
    private fun dizer(ctx: CommandContext<CommandSourceStack>, texto: String) = ctx.source.server.execute { ctx.source.sendSystemMessage(Component.literal(texto)) }
    private fun ator(ctx: CommandContext<CommandSourceStack>): UUID? = ctx.source.player?.uuid

    private fun pronto(ctx: CommandContext<CommandSourceStack>): ApoioAdmin? =
        apoio() ?: run { ctx.source.sendFailure(Component.literal("O CCSkins ainda nao iniciou (banco indisponivel?).")); null }

    fun registrar(d: CommandDispatcher<CommandSourceStack>) {
        val sugerirSkins = com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> { _, b ->
            SharedSuggestionProvider.suggest(apoio()?.catalogo()?.map { it.id } ?: emptyList(), b)
        }
        val raiz = Commands.literal("ccskins").requires { Permissoes.pode(it, Permissoes.ADMIN) }
        raiz.then(
            Commands.literal("dar").then(
                Commands.argument("jogador", EntityArgument.player()).then(
                    Commands.argument("skin", StringArgumentType.word()).suggests(sugerirSkins)
                        .executes { dar(it, 1, null) }
                        .then(
                            Commands.argument("quantidade", IntegerArgumentType.integer(1, ServicoAdmin.LIMITE_EMISSAO))
                                .executes { dar(it, IntegerArgumentType.getInteger(it, "quantidade"), null) }
                                .then(Commands.argument("especie", StringArgumentType.word()).executes { dar(it, IntegerArgumentType.getInteger(it, "quantidade"), StringArgumentType.getString(it, "especie")) }),
                        ),
                ),
            ),
        )
        raiz.then(
            Commands.literal("revogar").then(
                Commands.argument("uid", StringArgumentType.word()).executes { ctx ->
                    val a = pronto(ctx) ?: return@executes 0
                    val uid = runCatching { UUID.fromString(StringArgumentType.getString(ctx, "uid")) }.getOrNull()
                        ?: run { ctx.source.sendFailure(Component.literal("uid invalido")); return@executes 0 }
                    a.servico.revogar(ator(ctx), uid).thenAccept { ok -> dizer(ctx, if (ok) "Token $uid revogado." else "Nao revogado (nao existe, ja revogado ou esta aplicado a um Pokemon).") }
                    1
                },
            ),
        )
        raiz.then(
            Commands.literal("auditoria")
                .then(Commands.literal("token").then(Commands.argument("uid", StringArgumentType.word()).executes { ctx ->
                    val uid = runCatching { UUID.fromString(StringArgumentType.getString(ctx, "uid")) }.getOrNull()
                        ?: run { ctx.source.sendFailure(Component.literal("uid invalido")); return@executes 0 }
                    auditoria(ctx, uid, null)
                }))
                .then(Commands.literal("jogador").then(Commands.argument("jogador", GameProfileArgument.gameProfile()).executes { ctx ->
                    val perfil = GameProfileArgument.getGameProfiles(ctx, "jogador").firstOrNull() ?: return@executes 0
                    auditoria(ctx, null, perfil.id)
                })),
        )
        raiz.then(Commands.literal("listar").executes { ctx ->
            val a = pronto(ctx) ?: return@executes 0
            a.catalogo().forEach { ctx.source.sendSystemMessage(Component.literal("${it.id}: ${it.nome} [${it.colecao}] cmd=${it.customModelData} aspect=${it.aspect} especies=${it.especies.joinToString()}")) }
            1
        })
        raiz.then(Commands.literal("recarregar").executes { ctx ->
            val a = pronto(ctx) ?: return@executes 0
            a.recarregarConfig().forEach { ctx.source.sendSystemMessage(Component.literal(it)) }
            1
        })
        d.register(raiz)
    }

    private fun dar(ctx: CommandContext<CommandSourceStack>, quantidade: Int, especie: String?): Int {
        val a = pronto(ctx) ?: return 0
        val alvo = EntityArgument.getPlayer(ctx, "jogador")
        a.servico.emitir(ator(ctx), StringArgumentType.getString(ctx, "skin"), quantidade, alvo.uuid, especie).thenAccept { r ->
            ctx.source.server.execute {
                when (r) {
                    is ResultadoEmissao.Erro -> ctx.source.sendFailure(Component.literal(r.mensagem))
                    is ResultadoEmissao.Ok -> {
                        r.uids.forEach { a.portas.entregarToken(alvo.uuid, r.skin, it, r.especie) }
                        ctx.source.sendSystemMessage(Component.literal("$quantidade token(s) de ${r.skin.nome} entregue(s) a ${alvo.gameProfile.name}."))
                    }
                }
            }
        }
        return 1
    }

    private fun auditoria(ctx: CommandContext<CommandSourceStack>, token: UUID?, jogador: UUID?): Int {
        val a = pronto(ctx) ?: return 0
        a.servico.auditoria(token, jogador, 15).thenAccept { linhas ->
            ctx.source.server.execute {
                if (linhas.isEmpty()) ctx.source.sendSystemMessage(Component.literal("Nenhum registro."))
                else linhas.forEach { ctx.source.sendSystemMessage(Component.literal(it)) }
            }
        }
        return 1
    }
}
