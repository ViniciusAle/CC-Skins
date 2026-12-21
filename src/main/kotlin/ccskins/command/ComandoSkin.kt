package ccskins.command

import ccskins.real.TokenStack
import ccskins.servico.ResultadoAcao
import ccskins.servico.ServicoSkin
import com.cobblemon.mod.common.Cobblemon
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer

/** `/skin aplicar <slot>` (token na mao) e `/skin remover <slot> [colecao]`. Slot = posicao na party, 1 a 6. */
class ComandoSkin(private val servico: () -> ServicoSkin?) {
    fun registrar(d: CommandDispatcher<CommandSourceStack>) {
        d.register(
            Commands.literal("skin").requires { Permissoes.pode(it, Permissoes.USAR) }
                .then(Commands.literal("aplicar").then(Commands.argument("slot", IntegerArgumentType.integer(1, 6)).executes { aplicar(it.source.playerOrException, IntegerArgumentType.getInteger(it, "slot")) }))
                .then(
                    Commands.literal("remover").then(
                        Commands.argument("slot", IntegerArgumentType.integer(1, 6))
                            .executes { remover(it.source.playerOrException, IntegerArgumentType.getInteger(it, "slot"), null) }
                            .then(Commands.argument("colecao", StringArgumentType.word()).executes { remover(it.source.playerOrException, IntegerArgumentType.getInteger(it, "slot"), StringArgumentType.getString(it, "colecao")) }),
                    ),
                ),
        )
    }

    private fun dizer(p: ServerPlayer, texto: String) = p.server.execute { p.sendSystemMessage(Component.literal(texto)) }

    private fun aplicar(p: ServerPlayer, slot: Int): Int {
        val s = servico() ?: return indisponivel(p)
        val pk = Cobblemon.storage.getParty(p).get(slot - 1) ?: run { dizer(p, "Nao ha Pokemon no slot $slot."); return 0 }
        s.aplicar(p.uuid, pk.uuid, TokenStack.ler(p.mainHandItem)).thenAccept { r ->
            dizer(p, when (r) { is ResultadoAcao.Ok -> "Skin ${r.skin.nome} aplicada!"; is ResultadoAcao.Recusado -> r.motivo.mensagem })
        }
        return 1
    }

    private fun remover(p: ServerPlayer, slot: Int, colecao: String?): Int {
        val s = servico() ?: return indisponivel(p)
        val pk = Cobblemon.storage.getParty(p).get(slot - 1) ?: run { dizer(p, "Nao ha Pokemon no slot $slot."); return 0 }
        s.remover(p.uuid, pk.uuid, colecao).thenAccept { r ->
            dizer(p, when (r) { is ResultadoAcao.Ok -> "Skin ${r.skin.nome} removida; o token voltou para voce."; is ResultadoAcao.Recusado -> r.motivo.mensagem })
        }
        return 1
    }

    private fun indisponivel(p: ServerPlayer): Int { dizer(p, "O sistema de skins esta indisponivel agora."); return 0 }
}
