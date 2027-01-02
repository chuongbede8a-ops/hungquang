package dev.hungquang;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.Codec;
import java.util.function.Function;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.Entity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.command.CommandManager;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.item.Item.Settings;

public class HungQuang implements ModInitializer {
   public static final AttachmentType<Boolean> POWER = AttachmentRegistry.create(
      id("power"), b -> b.persistent(Codec.BOOL).copyOnDeath().syncWith(PacketCodecs.BOOLEAN, AttachmentSyncPredicate.all())
   );
   public static final AttachmentType<Boolean> KITSUNE = AttachmentRegistry.create(
      id("kitsune"), b -> b.persistent(Codec.BOOL).copyOnDeath().syncWith(PacketCodecs.BOOLEAN, AttachmentSyncPredicate.all())
   );
   public static final AttachmentType<Integer> TAILS = AttachmentRegistry.create(
      id("tails"), b -> b.persistent(Codec.INT).copyOnDeath().syncWith(PacketCodecs.VAR_INT, AttachmentSyncPredicate.all())
   );
   public static final AttachmentType<Boolean> BEAST_FORM = AttachmentRegistry.create(
      id("beast_form"), b -> b.persistent(Codec.BOOL).copyOnDeath().syncWith(PacketCodecs.BOOLEAN, AttachmentSyncPredicate.all())
   );
   public static Item FRUIT;
   public static Item SPEAR_VISUAL;
   public static Item KITSUNE_FRUIT;
   public static Item CLAW_VISUAL;

   public static Identifier id(String path) {
      return Identifier.of("hungquang", path);
   }

   public static boolean hasPower(Entity e) {
      return (Boolean)e.getAttachedOrElse(POWER, false);
   }

   public static boolean hasKitsune(Entity e) {
      return (Boolean)e.getAttachedOrElse(KITSUNE, false);
   }

   public static boolean isBeast(Entity e) {
      return (Boolean)e.getAttachedOrElse(BEAST_FORM, false);
   }

   public static int tails(Entity e) {
      return (Integer)e.getAttachedOrElse(TAILS, 0);
   }

   public static void addTails(Entity e, int amount) {
      e.setAttached(TAILS, Math.max(0, Math.min(300, tails(e) + amount)));
   }

   private static Item register(String name, Function<Settings, Item> factory) {
      RegistryKey<Item> key = RegistryKey.of(RegistryKeys.ITEM, id(name));
      return (Item)Registry.register(Registries.ITEM, key, factory.apply(new Settings().registryKey(key)));
   }

   public void onInitialize() {
      FRUIT = register("dawn_fruit", p -> new FruitItem(p.maxCount(1)));
      SPEAR_VISUAL = register("dawn_spear_visual", Item::new);
      KITSUNE_FRUIT = register("kitsune_fruit", p -> new KitsuneItem(p.maxCount(1)));
      CLAW_VISUAL = register("kitsune_claw_visual", Item::new);
      PayloadTypeRegistry.playC2S().register(Net.Swing.TYPE, Net.Swing.CODEC);
      PayloadTypeRegistry.playS2C().register(Net.Slash.TYPE, Net.Slash.CODEC);
      ServerPlayNetworking.registerGlobalReceiver(Net.Swing.TYPE, (payload, ctx) -> {
         ServerPlayerEntity p = ctx.player();
         if (hasKitsune(p)) {
            ClawCombat.swing(p);
         } else {
            SpearCombat.swing(p);
         }
      });
      PayloadTypeRegistry.playC2S().register(Net.Skill.TYPE, Net.Skill.CODEC);
      PayloadTypeRegistry.playS2C().register(Net.Fx.TYPE, Net.Fx.CODEC);
      ServerPlayNetworking.registerGlobalReceiver(Net.Skill.TYPE, (payload, ctx) -> Skills.input(ctx.player(), payload.skill(), payload.down()));
      PayloadTypeRegistry.playS2C().register(Net.Hud.TYPE, Net.Hud.CODEC);
      PayloadTypeRegistry.playS2C().register(KitsuneHudPacket.TYPE, KitsuneHudPacket.CODEC);
      Skills.init();
      Ultimate.init();
      KitsuneSkills.init();
      KitsuneMoves.init();
      CommandRegistrationCallback.EVENT.register((dispatcher, access, env) -> {
         for (String root : new String[]{"light", "kitsune"}) {
            boolean fox = root.equals("kitsune");
            var node = CommandManager.literal(root)
               .requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
               .then(CommandManager.literal("give").executes(c -> {
                  c.getSource().getPlayerOrThrow().getInventory().insertStack(new ItemStack(fox ? KITSUNE_FRUIT : FRUIT));
                  return 1;
               }))
               .then(CommandManager.literal("clear").executes(c -> {
                  ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                  if (fox) {
                     p.setAttached(KITSUNE, false);
                     p.setAttached(TAILS, 0);
                     p.setAttached(BEAST_FORM, false);
                  } else {
                     p.setAttached(POWER, false);
                  }
                  return 1;
               }))
               .then(CommandManager.literal("nocooldown").then(CommandManager.argument("on", BoolArgumentType.bool()).executes(c -> {
                  ServerPlayerEntity p = c.getSource().getPlayerOrThrow();
                  if (BoolArgumentType.getBool(c, "on")) {
                     Skills.NO_COOLDOWN.add(p.getUuid());
                  } else {
                     Skills.NO_COOLDOWN.remove(p.getUuid());
                  }
                  return 1;
               })));
            if (fox) {
               node.then(CommandManager.literal("tails").then(CommandManager.argument("n", IntegerArgumentType.integer(0, 3)).executes(c -> {
                  c.getSource().getPlayerOrThrow().setAttached(TAILS, IntegerArgumentType.getInteger(c, "n") * 100);
                  return 1;
               })));
            }
            dispatcher.register(node);
         }
      });
   }
}
