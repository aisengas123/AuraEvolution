package ru.auraevolution;

import com.mojang.brigadier.arguments.LongArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod(AuraEvolution.MOD_ID)
public final class AuraEvolution {
    public static final String MOD_ID = "auraevolution";
    private static final String AURA_KEY = "auraevolution.aura";
    private static final String GATE_KEY = "auraevolution.gate";
    private static final String QUEST_KEY = "auraevolution.quest_complete";
    private static final long MAX_AURA = 1_000_000L;
    // Each threshold is a hard cap until the matching milestone quest is completed.
    private static final long[] GATES = {100, 1_000, 10_000, 50_000, 100_000, 500_000, 1_000_000};

    public AuraEvolution() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void onMobKilled(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player
                && !event.getEntity().level().isClientSide()) {
            awardAura(player, 10);
        }
    }

    @SubscribeEvent
    public void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("aura")
            .then(Commands.literal("status").executes(ctx -> {
                ServerPlayer player = ctx.getSource().getPlayerOrException();
                long aura = getAura(player);
                int gate = getGate(player);
                player.sendSystemMessage(Component.literal("Aura: " + aura + " / " + MAX_AURA
                    + " | Barrier: " + (gate < GATES.length ? GATES[gate] : "none")));
                return 1;
            }))
            .then(Commands.literal("quest")
                .then(Commands.literal("complete").executes(ctx -> {
                    ServerPlayer player = ctx.getSource().getPlayerOrException();
                    int gate = getGate(player);
                    if (gate >= GATES.length) {
                        player.sendSystemMessage(Component.literal("All aura trials are complete."));
                        return 0;
                    }
                    if (getAura(player) < GATES[gate]) {
                        player.sendSystemMessage(Component.literal("Reach " + GATES[gate] + " aura first."));
                        return 0;
                    }
                    player.getPersistentData().putBoolean(QUEST_KEY, true);
                    player.sendSystemMessage(Component.literal("Milestone quest completed. Aura progression unlocked!"));
                    return 1;
                })))
            .then(Commands.literal("add")
                .requires(source -> source.hasPermission(2))
                .then(Commands.argument("amount", LongArgumentType.longArg(1, MAX_AURA))
                    .executes(ctx -> {
                        ServerPlayer target = ctx.getSource().getPlayerOrException();
                        awardAura(target, LongArgumentType.getLong(ctx, "amount"));
                        return 1;
                    })))
        );
    }

    public static long getAura(ServerPlayer player) {
        if (!player.getPersistentData().contains(AURA_KEY)) {
            player.getPersistentData().putLong(AURA_KEY, 1L);
        }
        return player.getPersistentData().getLong(AURA_KEY);
    }

    public static int getGate(ServerPlayer player) {
        return player.getPersistentData().getInt(GATE_KEY);
    }

    public static void awardAura(ServerPlayer player, long amount) {
        var data = player.getPersistentData();
        long current = getAura(player);
        int gate = getGate(player);
        if (gate < GATES.length && current >= GATES[gate]) {
            if (data.getBoolean(QUEST_KEY)) {
                data.putInt(GATE_KEY, gate + 1);
                data.putBoolean(QUEST_KEY, false);
                gate++;
            } else {
                player.sendSystemMessage(Component.literal("Aura barrier " + GATES[gate]
                    + " reached. Complete /aura quest complete to continue."));
                return;
            }
        }
        long cap = gate < GATES.length ? GATES[gate] : MAX_AURA;
        long next = Math.min(MAX_AURA, Math.min(cap, current + amount));
        data.putLong(AURA_KEY, next);
        player.sendSystemMessage(Component.literal("Aura +" + (next - current) + " (" + next + ")"));
        if (next >= cap && gate < GATES.length) {
            player.sendSystemMessage(Component.literal("Aura barrier reached: " + cap
                + ". Complete /aura quest complete to unlock the next stage."));
        }
    }
}
