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
    public static Item FRUIT, SPEAR_VISUAL;

    public static Identifier id(String path) { return Identifier.fromNamespaceAndPath("hungquang", path); }

    public static boolean hasPower(net.minecraft.world.entity.Entity e) {
        return e.getAttachedOrElse(POWER, false);
    }

    private static Item register(String name, Function<Item.Properties, Item> factory) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id(name));
        return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(new Item.Properties().setId(key)));
    }

    @Override
    public void onInitialize() {
        FRUIT = register("dawn_fruit", p -> new FruitItem(p.stacksTo(1)));
        SPEAR_VISUAL = register("dawn_spear_visual", Item::new);

        PayloadTypeRegistry.playC2S().register(Net.Swing.TYPE, Net.Swing.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.Slash.TYPE, Net.Slash.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Net.Swing.TYPE, (payload, ctx) -> SpearCombat.swing(ctx.player()));

        PayloadTypeRegistry.playC2S().register(Net.Skill.TYPE, Net.Skill.CODEC);
        PayloadTypeRegistry.playS2C().register(Net.Fx.TYPE, Net.Fx.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(Net.Skill.TYPE,
            (payload, ctx) -> Skills.input(ctx.player(), payload.skill(), payload.down()));
        PayloadTypeRegistry.playS2C().register(Net.Hud.TYPE, Net.Hud.CODEC);
        Skills.init();
        Ultimate.init();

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
    }
}
