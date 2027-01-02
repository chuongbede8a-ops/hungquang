package dev.hungquang;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.commands.Commands;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import com.mojang.serialization.Codec;
import java.util.function.Function;

public class HungQuang implements ModInitializer {
    public static final AttachmentType<Boolean> POWER = AttachmentRegistry.create(id("power"),
        b -> b.persistent(Codec.BOOL).copyOnDeath()
              .syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));
    public static final AttachmentType<Boolean> KITSUNE = AttachmentRegistry.create(id("kitsune"),
        b -> b.persistent(Codec.BOOL).copyOnDeath()
              .syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));
    public static final AttachmentType<Integer> TAILS = AttachmentRegistry.create(id("tails"),
        b -> b.persistent(Codec.INT).copyOnDeath()
              .syncWith(ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all()));
    public static final AttachmentType<Boolean> BEAST_FORM = AttachmentRegistry.create(id("beast_form"),
        b -> b.persistent(Codec.BOOL).copyOnDeath()
              .syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.all()));
    public static Item FRUIT, SPEAR_VISUAL, KITSUNE_FRUIT, CLAW_VISUAL;

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath("hungquang", path); }

    public static boolean hasPower(net.minecraft.world.entity.Entity e) {
        return e.getAttachedOrElse(POWER, false);
    }

    public static boolean hasKitsune(net.minecraft.world.entity.Entity e) {
        return e.getAttachedOrElse(KITSUNE, false);
    }

    public static boolean isBeast(net.minecraft.world.entity.Entity e) {
        return e.getAttachedOrElse(BEAST_FORM, false);
    }

    public static int tails(net.minecraft.world.entity.Entity e) {
        return e.getAttachedOrElse(TAILS, 0);
    }

    public static void addTails(net.minecraft.world.entity.Entity e, int amount) {
        e.setAttached(TAILS, Math.max(0, Math.min(ClawCombat.TAILS_MAX, tails(e) + amount)));
    }

    private static Item register(String name, Function<Item.Properties, Item> factory) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(new Item.Properties().setId(key)));
    }

    @Override
    public void onInitialize() {
        FRUIT = register("dawn_fruit", p -> new FruitItem(p.stacksTo(1)));
        SPEAR_VISUAL = register("dawn_spear_visual", Item::new);
        KITSUNE_FRUIT = register("kitsune_fruit", p -> new KitsuneItem(p.stacksTo(1)));
        CLAW_VISUAL = register("kitsune_claw_visual", Item::new);

        PayloadTypeRegistry.playC2S().register(Net.Swing.TYPE, Net.Swing.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.Slash.TYPE, Net.Slash.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Net.Swing.TYPE, (payload, ctx) -> {
            ServerPlayer p = ctx.player();
            if (hasKitsune(p)) ClawCombat.swing(p); else SpearCombat.swing(p);
        });

        PayloadTypeRegistry.playC2S().register(Net.Skill.TYPE, Net.Skill.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.Fx.TYPE, Net.Fx.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Net.Skill.TYPE,
            (payload, ctx) -> Skills.input(ctx.player(), payload.skill(), payload.down()));
        PayloadTypeRegistry.playS2C().register(Net.Hud.TYPE, Net.Hud.CODEC);
        Skills.init();
        Ultimate.init();
        KitsuneSkills.init();

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
            Commands.literal("light").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("give").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    p.getInventory().add(new ItemStack(FRUIT));
                    return 1;
                }))
                .then(Commands.literal("nocooldown")
                    .then(Commands.argument("on", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c -> {
                        ServerPlayer p = c.getSource().getPlayerOrException();
                        boolean on = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "on");
                        if (on) Skills.NO_COOLDOWN.add(p.getUUID()); else Skills.NO_COOLDOWN.remove(p.getUUID());
                        p.sendSystemMessage(Component.literal("No cooldown: " + on));
                        return 1;
                    })))
                .then(Commands.literal("clear").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    p.setAttached(POWER, false);
                    p.sendSystemMessage(Component.literal("Đã gỡ năng lực."));
                    return 1;
                }))));

        CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> dispatcher.register(
            Commands.literal("kitsune").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("give").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    p.getInventory().add(new ItemStack(KITSUNE_FRUIT));
                    return 1;
                }))
                .then(Commands.literal("clear").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    p.setAttached(KITSUNE, false);
                    p.setAttached(TAILS, 0);
                    p.setAttached(BEAST_FORM, false);
                    p.sendSystemMessage(Component.literal("Đã gỡ năng lực Kitsune."));
                    return 1;
                }))
                .then(Commands.literal("tails")
                    .then(Commands.argument("n", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 3)).executes(c -> {
                        ServerPlayer p = c.getSource().getPlayerOrException();
                        int n = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "n");
                        p.setAttached(TAILS, n * 100);
                        p.sendSystemMessage(Component.literal("Thanh đuôi: " + n));
                        return 1;
                    })))
                .then(Commands.literal("nocooldown")
                    .then(Commands.argument("on", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(c -> {
                        ServerPlayer p = c.getSource().getPlayerOrException();
                        boolean on = com.mojang.brigadier.arguments.BoolArgumentType.getBool(c, "on");
                        if (on) Skills.NO_COOLDOWN.add(p.getUUID()); else Skills.NO_COOLDOWN.remove(p.getUUID());
                        p.sendSystemMessage(Component.literal("No cooldown: " + on));
                        return 1;
                    })))));
    }
}
