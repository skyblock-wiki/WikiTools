package org.hsw.wikitools.feature.copy_opened_ui;

import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.hsw.wikitools.ModProperties;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BestiaryScanner {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    protected static final int BESTIARY_INFO_SLOT = 4;
    protected static final Pattern BESTIARY_MOB_LEVEL_NAME_PATTERN = Pattern.compile("\\[Lv([\\d,]+)] (.+)");
    protected static final Pattern NUMBER_PATTERN = Pattern.compile("[\\d,]+");
    protected static final Pattern MOB_TYPE_PATTERN = Pattern.compile("[a-zA-Z]+");

    protected static boolean isInBestiaryMenu(int rows, List<ItemStack> items) {
        if (rows == 6 && !items.get(BESTIARY_INFO_SLOT).isEmpty()) {
            ItemStack infoItem = items.get(BESTIARY_INFO_SLOT);
            ItemLore lore = infoItem.get(DataComponents.LORE);
            if (lore == null) {
                return false;
            }

            for (Component line : lore.lines()) {
                if (line.getString().contains("Overall Progress") || line.getString().contains("Progress to")) {
                    return true;
                }
            }
        }
        return false;
    }

    protected static void processBestiaryData(List<ItemStack> items) {
        ItemStack infoItem = items.get(BESTIARY_INFO_SLOT);
        ItemLore infoItemLore = infoItem.get(DataComponents.LORE);

        // boss or miniboss
        String mobCategory = findBestiaryMobCategory(infoItemLore == null ? List.of() : infoItemLore.lines());

        for (ItemStack item : items) {

            String itemName = item.getHoverName().getString();
            Matcher matcher = BESTIARY_MOB_LEVEL_NAME_PATTERN.matcher(itemName);
            if (!matcher.find()) continue;

            String levelString = matcher.group(1);
            int levelNumber;
            try {
                levelNumber = Integer.parseInt(levelString.replace(",", ""));
            } catch (NumberFormatException e) {
                Minecraft.getInstance().gui.chatListener().handleSystemMessage(Component.literal("uh oh failed to parse number " + levelString), false);
                continue;
            }
            String name = matcher.group(2);

            ItemLore lore = item.get(DataComponents.LORE);
            if (lore == null) continue;
            List<Component> lines = lore.lines();

            JsonObject json = new JsonObject();
            json.add("level", new JsonPrimitive(levelNumber));
            json.add("name", new JsonPrimitive(name));

            List<String> mobTypes = findBestiaryMobTypes(lines);
            if (!mobTypes.isEmpty()) {
                JsonArray array = new JsonArray();
                for (String mobType : mobTypes) {
                    array.add(mobType);
                }
                json.add("mob_types", array);
            }

            if (mobCategory != null) {
                json.add("category", new JsonPrimitive(mobCategory));
            }

            Integer health = findBestiaryDataValue(lines, "Health");
            addToJson(json, "health", health);

            Integer damage = findBestiaryDataValue(lines, "Damage");
            addToJson(json, "damage", damage);

            Integer defense = findBestiaryDataValue(lines, "Defense");
            addToJson(json, "defense", defense);

            Integer magicResistance = findBestiaryDataValue(lines, "Magic Resistance");
            addToJson(json, "magic_damage_resistance_percentage", magicResistance);

            Integer coins = findBestiaryDataValue(lines, "Coins per Kill");
            addToJson(json, "coins", coins);

            Integer combatExp = findBestiaryDataValue(lines, "Combat Exp");
            addToJson(json, "combat_xp", combatExp);

            Integer fishingExp = findBestiaryDataValue(lines, "Fishing Exp");
            addToJson(json, "fishing_xp", fishingExp);

            Integer xpOrbs = findBestiaryDataValue(lines, "XP Orbs");
            addToJson(json, "xp_orbs", xpOrbs);

            save(json, name, levelNumber);
        }
    }

    private static Integer findBestiaryDataValue(List<Component> lines, String key) {
        for (Component line : lines) {
            String text = line.getString();
            if (text.startsWith(key + ":")) {
                Matcher matcher = NUMBER_PATTERN.matcher(text);
                if (matcher.find()) {
                    String foundText = matcher.group();
                    try {
                        return Integer.parseInt(foundText.replace(",", ""));
                    } catch (NumberFormatException e) {
                        Minecraft.getInstance().gui.chatListener().handleSystemMessage(Component.literal("uh oh failed to parse number " + foundText), false);
                    }
                }
            }
        }
        return null;
    }

    private static List<String> findBestiaryMobTypes(List<Component> lines) {
        List<String> types = new ArrayList<>();

        for (Component line : lines) {
            String text = line.getString();
            if (!text.startsWith("Mob Types:")) continue;

            String mobTypeSection = text.replace("Mob Types:", "");
            Matcher matcher = MOB_TYPE_PATTERN.matcher(mobTypeSection);
            while (matcher.find()) {
                types.add(matcher.group());
            }

            break;
        }

        return types;
    }

    @Nullable
    private static String findBestiaryMobCategory(List<Component> lines) {
        for (Component line : lines) {
            String text = line.getString();
            if (text.startsWith("Category:")) {
                return text.replace("Category:", "").trim();
            }
        }

        return null;
    }

    private static void addToJson(JsonObject json, String key, Integer possibleValue) {
        if (possibleValue != null) {
            json.add(key, new JsonPrimitive(possibleValue));
        }
    }

    public static void save(JsonObject bundle, String mobName, int mobLevel) {
        String fileName = mobName + "_" + mobLevel + ".json";
        try {
            Path path = getBestiaryJsonsPath(fileName);
            String json = GSON.toJson(bundle);
            Files.writeString(path, json);
            MutableComponent component = Component.literal("Saved " + fileName)
                    .withStyle(ChatFormatting.UNDERLINE)
                    .withStyle(s -> s.withClickEvent(new ClickEvent.OpenFile(path.toFile())));

            MutableComponent folderClick = Component.literal("(folder)")
                    .withStyle(ChatFormatting.GRAY)
                    .withStyle(ChatFormatting.UNDERLINE)
                    .withStyle(s -> s.withClickEvent(new ClickEvent.OpenFile(path.getParent().toFile())));

            component.append(Component.literal(" ").withStyle(ChatFormatting.RESET)).append(folderClick);

            Minecraft.getInstance().gui.chatListener().handleSystemMessage(component, false);
        } catch (Exception e) {
            ModProperties.LOGGER.error("Failed to save {}.json config file :(", fileName, e);
        }
    }

    private static Path getBestiaryJsonsPath(String fileName) {
        Path path = FabricLoader.getInstance().getGameDir().resolve("bestiary_data").resolve(fileName);
        File directoryFile = path.toFile().getParentFile();
        if (directoryFile.mkdirs()) {
            ModProperties.LOGGER.info("Made config directory {}", directoryFile);
        }
        return path;
    }
}
