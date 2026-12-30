package com.maksim.furnaceboat;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

public class BoatWorkshopScreen extends HandledScreen<BoatWorkshopScreenHandler> {
    private static final Identifier TEXTURE = Identifier.of(FurnaceBoatMod.MOD_ID, "textures/gui/boat_workshop.png");
    private static final Identifier ICONS = Identifier.of(FurnaceBoatMod.MOD_ID, "textures/gui/boat_workshop_icons.png");

    private static final int BG_W = 220;
    private static final int BG_H = 256;

    // Coordinates inside the 256x256 GUI texture
    private static final int ARROW_X = 167;
    private static final int ARROW_Y = 29;
    private static final int ARROW_W = 26;
    private static final int ARROW_H = 10;
    private static final int LIT_ARROW_U = 224;
    private static final int LIT_ARROW_V = 0;

    private static final int FLAME_X = 149;
    private static final int FLAME_Y = 36;
    private static final int FLAME_SIZE = 14;
    private static final int LIT_FLAME_U = 224;
    private static final int LIT_FLAME_V = 20;

    // Icon sheet (256x256): crafting table u=0, furnace u=16, check u=32, cross u=40, chest u=48, bed u=64
    private static final int ICON_TABLE_U = 0;
    private static final int ICON_FURNACE_U = 16;
    private static final int ICON_CHECK_U = 32;
    private static final int ICON_CROSS_U = 40;
    private static final int ICON_CHEST_U = 48;
    private static final int ICON_BED_U = 64;

    // Part states
    private static final int STATE_MISSING = 0;
    private static final int STATE_LOCKED = 1;
    private static final int STATE_USABLE = 2;

    // "Sleep" button (GUI-relative coordinates), placed right of the chest header
    private static final int BED_BTN_X = 159;
    private static final int BED_BTN_Y = 70;
    private static final int BED_BTN_W = 54;
    private static final int BED_BTN_H = 18;

    // Upgrade row between the chest and the player inventory
    private static final int LEVEL_PIPS_X = 8;
    private static final int LEVEL_PIPS_Y = 149;
    private static final int LEVEL_PIP_SIZE = 8;
    private static final int LEVEL_PIP_GAP = 1;
    private static final int UPGRADE_BTN_X = 98;
    private static final int UPGRADE_BTN_Y = 144;
    private static final int UPGRADE_BTN_W = 114;
    private static final int UPGRADE_BTN_H = 18;

    private static final int TITLE_COLOR = 0x404040;
    private static final int LOCKED_COLOR = 0xA32020;
    private static final int LOCKED_LEVEL_COLOR = 0x8A4B00;
    private static final int LOCK_MESSAGE_COLOR = 0xFFFFE08A;

    public BoatWorkshopScreen(BoatWorkshopScreenHandler handler, PlayerInventory inventory, Text title) {
        super(handler, inventory, title);
        this.backgroundWidth = BG_W;
        this.backgroundHeight = BG_H;
    }

    private static int partState(int position, int level) {
        if (position <= 0) {
            return STATE_MISSING;
        }
        return position <= level ? STATE_USABLE : STATE_LOCKED;
    }

    @Override
    protected void drawBackground(DrawContext context, float delta, int mouseX, int mouseY) {
        int x = this.x;
        int y = this.y;
        int level = this.handler.getLevel();

        context.drawTexture(TEXTURE, x, y, 0, 0, BG_W, BG_H);

        boolean furnaceUsable = partState(this.handler.getFurnacePosition(), level) == STATE_USABLE;
        if (furnaceUsable) {
            float cook = this.handler.getCookProgress();
            if (cook > 0.0F) {
                int w = MathHelper.clamp(Math.round(ARROW_W * cook), 1, ARROW_W);
                context.drawTexture(TEXTURE, x + ARROW_X, y + ARROW_Y, LIT_ARROW_U, LIT_ARROW_V, w, ARROW_H);
            }
            float burn = this.handler.getBurnProgress();
            if (burn > 0.0F) {
                int h = MathHelper.clamp(Math.round(FLAME_SIZE * burn), 1, FLAME_SIZE);
                context.drawTexture(TEXTURE,
                        x + FLAME_X, y + FLAME_Y + FLAME_SIZE - h,
                        LIT_FLAME_U, LIT_FLAME_V + FLAME_SIZE - h,
                        FLAME_SIZE, h);
            }
        }

        // Dim locked sections so it's obvious they can't be used yet
        if (partState(this.handler.getTablePosition(), level) != STATE_USABLE) {
            context.fill(x + 6, y + 14, x + 131, y + 71, 0x8820242C);
        }
        if (!furnaceUsable) {
            context.fill(x + 135, y + 14, x + 217, y + 71, 0x8820242C);
        }
        if (partState(this.handler.getChestPosition(), level) != STATE_USABLE) {
            context.fill(x + 26, y + 86, x + 192, y + 143, 0x8820242C);
        }
    }

    @Override
    protected void drawForeground(DrawContext context, int mouseX, int mouseY) {
        int level = this.handler.getLevel();
        int relMouseX = mouseX - this.x;
        int relMouseY = mouseY - this.y;

        int tablePos = this.handler.getTablePosition();
        int furnacePos = this.handler.getFurnacePosition();
        int chestPos = this.handler.getChestPosition();
        int bedPos = this.handler.getBedPosition();
        int tableState = partState(tablePos, level);
        int furnaceState = partState(furnacePos, level);
        int chestState = partState(chestPos, level);
        int bedState = partState(bedPos, level);

        // ---- Headers with component icons and status badge ----
        Text craftTitle = Text.translatable("gui.furnaceboat.crafting");
        Text furnaceTitle = Text.translatable("gui.furnaceboat.furnace");
        Text chestTitle = Text.translatable("gui.furnaceboat.chest");

        context.drawTexture(ICONS, 8, 1, ICON_TABLE_U, 0, 16, 16);
        context.drawText(this.textRenderer, craftTitle, 27, 5, headerColor(tableState), false);
        int craftBadgeX = 27 + this.textRenderer.getWidth(craftTitle) + 3;
        drawBadge(context, craftBadgeX, 5, tableState);

        context.drawTexture(ICONS, 137, 1, ICON_FURNACE_U, 0, 16, 16);
        context.drawText(this.textRenderer, furnaceTitle, 156, 5, headerColor(furnaceState), false);
        int furnaceBadgeX = 156 + this.textRenderer.getWidth(furnaceTitle) + 3;
        drawBadge(context, furnaceBadgeX, 5, furnaceState);

        // Chest header
        context.drawTexture(ICONS, 8, 71, ICON_CHEST_U, 0, 16, 16);
        context.drawText(this.textRenderer, chestTitle, 27, 75, headerColor(chestState), false);
        int chestBadgeX = 27 + this.textRenderer.getWidth(chestTitle) + 3;
        drawBadge(context, chestBadgeX, 75, chestState);

        // "Sleep" button (bed)
        int bx = BED_BTN_X;
        int by = BED_BTN_Y;
        int bw = BED_BTN_W;
        int bh = BED_BTN_H;
        boolean bedHovered = isInside(relMouseX, relMouseY, bx, by, bw, bh);
        boolean bedUsable = bedState == STATE_USABLE;
        int bedFill = !bedUsable ? 0xFF8C8C8C : (bedHovered ? 0xFFC2C2C2 : 0xFFA8A8A8);
        context.fill(bx, by, bx + bw, by + bh, 0xFF373737);
        context.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, bedFill);
        context.fill(bx + 1, by + 1, bx + bw - 1, by + 2, bedUsable ? 0xFFFFFFFF : 0xFFB5B5B5);
        context.fill(bx + 1, by + bh - 2, bx + bw - 1, by + bh - 1, 0xFF6E6E6E);
        context.drawTexture(ICONS, bx + 3, by + 1, ICON_BED_U, 0, 16, 16);
        drawBadge(context, bx + 11, by + 9, bedState);
        Text sleepTitle = Text.translatable("gui.furnaceboat.sleep");
        int sleepColor = headerColor(bedState);
        if (bedUsable && bedHovered) {
            sleepColor = 0xFF202020;
        } else if (!bedUsable) {
            sleepColor = 0xFF5A5A5A;
        }
        context.drawText(this.textRenderer, sleepTitle, bx + 21, by + 5, sleepColor, false);

        context.drawText(this.textRenderer, Text.translatable("gui.furnaceboat.inventory"),
                28, 166, TITLE_COLOR, false);

        // ---- Locked section hints ----
        if (tableState != STATE_USABLE) {
            drawLock(context, 68, 34);
            drawCenteredText(context, sectionHint(tableState, tablePos, "gui.furnaceboat.need_table"), 68, 48);
        }
        if (furnaceState != STATE_USABLE) {
            drawLock(context, 176, 34);
            drawCenteredText(context, sectionHint(furnaceState, furnacePos, "gui.furnaceboat.need_furnace"), 176, 48);
        }
        if (chestState != STATE_USABLE) {
            drawLock(context, 110, 108);
            drawCenteredText(context, sectionHint(chestState, chestPos, "gui.furnaceboat.need_chest"), 110, 122);
        }

        // ---- Level indicator and upgrade button ----
        drawUpgradeRow(context, relMouseX, relMouseY, level);
    }

    private static int headerColor(int state) {
        if (state == STATE_USABLE) {
            return TITLE_COLOR;
        }
        return state == STATE_MISSING ? LOCKED_COLOR : LOCKED_LEVEL_COLOR;
    }

    private static Text sectionHint(int state, int position, String missingKey) {
        if (state == STATE_MISSING) {
            return Text.translatable(missingKey);
        }
        return Text.translatable("gui.furnaceboat.need_level", position);
    }

    private static void drawBadge(DrawContext context, int x, int y, int state) {
        if (state == STATE_USABLE) {
            context.drawTexture(ICONS, x, y, ICON_CHECK_U, 0, 8, 8);
        } else if (state == STATE_MISSING) {
            context.drawTexture(ICONS, x, y, ICON_CROSS_U, 0, 8, 8);
        } else {
            drawLockBadge(context, x, y);
        }
    }

    private static void drawLockBadge(DrawContext context, int x, int y) {
        final int dark = 0xFF6B4A00;
        final int gold = 0xFFE0A72E;
        final int goldLight = 0xFFFFE07A;
        final int key = 0xFF4A3512;
        // Shackle
        context.fill(x + 2, y, x + 6, y + 1, dark);
        context.fill(x + 1, y + 1, x + 3, y + 4, dark);
        context.fill(x + 5, y + 1, x + 7, y + 4, dark);
        // Body
        context.fill(x, y + 3, x + 8, y + 8, dark);
        context.fill(x + 1, y + 4, x + 7, y + 7, gold);
        context.fill(x + 1, y + 4, x + 7, y + 5, goldLight);
        // Keyhole
        context.fill(x + 3, y + 5, x + 5, y + 6, key);
        context.fill(x + 3, y + 6, x + 5, y + 7, key);
    }

    private void drawUpgradeRow(DrawContext context, int relMouseX, int relMouseY, int level) {
        // Level pips
        for (int i = 0; i < FurnaceBoatMod.MAX_LEVEL; i++) {
            int px = LEVEL_PIPS_X + i * (LEVEL_PIP_SIZE + LEVEL_PIP_GAP);
            int py = LEVEL_PIPS_Y;
            context.fill(px, py, px + LEVEL_PIP_SIZE, py + LEVEL_PIP_SIZE, 0xFF373737);
            int fill = i < level ? 0xFFE0A72E : 0xFF7A7A7A;
            context.fill(px + 1, py + 1, px + LEVEL_PIP_SIZE - 1, py + LEVEL_PIP_SIZE - 1, fill);
            if (i < level) {
                context.fill(px + 1, py + 1, px + LEVEL_PIP_SIZE - 1, py + 2, 0xFFFFE07A);
            }
        }
        Text levelText = Text.translatable("gui.furnaceboat.level_short", level);
        int levelTextX = UPGRADE_BTN_X - 4 - this.textRenderer.getWidth(levelText);
        context.drawText(this.textRenderer, levelText, levelTextX, 149, TITLE_COLOR, false);

        // Upgrade button: the icon shows the first required material, the tooltip lists all of them
        int bx = UPGRADE_BTN_X;
        int by = UPGRADE_BTN_Y;
        int bw = UPGRADE_BTN_W;
        int bh = UPGRADE_BTN_H;
        boolean maxed = level >= FurnaceBoatMod.MAX_LEVEL;
        List<FurnaceBoatMod.UpgradeRequirement> requirements = maxed
                ? List.of()
                : FurnaceBoatMod.getUpgradeRequirements(level, this.handler.getBoatType());
        boolean enough = this.hasAllMaterials(requirements);
        boolean hovered = isInside(relMouseX, relMouseY, bx, by, bw, bh);

        int fill = maxed ? 0xFF8C8C8C : (hovered ? 0xFFC2C2C2 : 0xFFA8A8A8);
        context.fill(bx, by, bx + bw, by + bh, 0xFF373737);
        context.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, fill);
        context.fill(bx + 1, by + 1, bx + bw - 1, by + 2, maxed ? 0xFFB5B5B5 : 0xFFFFFFFF);
        context.fill(bx + 1, by + bh - 2, bx + bw - 1, by + bh - 1, 0xFF6E6E6E);

        if (maxed) {
            Text maxText = Text.translatable("gui.furnaceboat.upgrade_max");
            int tw = this.textRenderer.getWidth(maxText);
            context.drawText(this.textRenderer, maxText, bx + (bw - tw) / 2, by + 5, 0xFF2E6B2E, false);
        } else if (!requirements.isEmpty()) {
            FurnaceBoatMod.UpgradeRequirement first = requirements.get(0);
            ItemStack display = new ItemStack(first.displayItem(), first.count());
            Text upgradeText = requirements.size() > 1
                    ? Text.translatable("gui.furnaceboat.upgrade_more",
                            Text.translatable("gui.furnaceboat.upgrade"), requirements.size() - 1)
                    : Text.translatable("gui.furnaceboat.upgrade");
            int iconW = 18;
            int textW = this.textRenderer.getWidth(upgradeText);
            int totalWidth = iconW + 2 + textW;
            int startX = bx + Math.max(3, (bw - totalWidth) / 2);
            context.drawItem(display, startX, by + 1);
            context.drawItemInSlot(this.textRenderer, display, startX, by + 1);
            int textColor = !enough ? 0xFF8B2E2E : (hovered ? 0xFF1A1A1A : 0xFF404040);
            context.drawText(this.textRenderer, upgradeText, startX + iconW + 2, by + 5, textColor, false);
        }
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        List<Text> tooltip = null;
        if (this.isBedButtonHovered(mouseX, mouseY)) {
            tooltip = this.getBedTooltip();
        } else if (this.isUpgradeButtonHovered(mouseX, mouseY)) {
            tooltip = this.getUpgradeTooltip();
        }
        if (tooltip != null && !tooltip.isEmpty()) {
            context.drawTooltip(this.textRenderer, tooltip, mouseX, mouseY);
        }
    }

    private List<Text> getBedTooltip() {
        int pos = this.handler.getBedPosition();
        int state = partState(pos, this.handler.getLevel());
        if (state == STATE_USABLE) {
            return List.of(Text.translatable("gui.furnaceboat.sleep_tooltip"));
        }
        if (state == STATE_MISSING) {
            return List.of(Text.translatable("gui.furnaceboat.need_bed_tooltip").formatted(Formatting.RED));
        }
        return List.of(Text.translatable("gui.furnaceboat.tooltip_need_level", pos).formatted(Formatting.GOLD));
    }

    private List<Text> getUpgradeTooltip() {
        int level = this.handler.getLevel();
        if (level >= FurnaceBoatMod.MAX_LEVEL) {
            return List.of(Text.translatable("gui.furnaceboat.upgrade_max_tooltip").formatted(Formatting.GOLD));
        }
        int next = level + 1;
        List<Text> lines = new ArrayList<>();
        lines.add(Text.translatable("gui.furnaceboat.upgrade_tooltip_title", next).formatted(Formatting.GOLD));
        lines.add(Text.translatable("gui.furnaceboat.upgrade_tooltip_effect_" + next).formatted(Formatting.GRAY));
        List<FurnaceBoatMod.UpgradeRequirement> requirements =
                FurnaceBoatMod.getUpgradeRequirements(level, this.handler.getBoatType());
        boolean allEnough = true;
        for (FurnaceBoatMod.UpgradeRequirement requirement : requirements) {
            int have = this.countMaterials(requirement);
            boolean enough = have >= requirement.count();
            if (!enough) {
                allEnough = false;
            }
            lines.add(Text.translatable("gui.furnaceboat.upgrade_tooltip_cost", requirement.count(),
                    requirement.getName(), have).formatted(enough ? Formatting.WHITE : Formatting.RED));
        }
        if (!allEnough) {
            lines.add(Text.translatable("gui.furnaceboat.upgrade_tooltip_missing").formatted(Formatting.RED));
        }
        return lines;
    }

    private int countMaterials(FurnaceBoatMod.UpgradeRequirement requirement) {
        if (this.client == null || this.client.player == null) {
            return 0;
        }
        return FurnaceBoatMod.countMatching(this.client.player, requirement);
    }

    private boolean hasAllMaterials(List<FurnaceBoatMod.UpgradeRequirement> requirements) {
        for (FurnaceBoatMod.UpgradeRequirement requirement : requirements) {
            if (this.countMaterials(requirement) < requirement.count()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && this.isBedButtonHovered(mouseX, mouseY)) {
            int state = partState(this.handler.getBedPosition(), this.handler.getLevel());
            if (state == STATE_USABLE && this.client != null && this.client.interactionManager != null) {
                this.client.interactionManager.clickButton(this.handler.syncId, BoatWorkshopScreenHandler.BUTTON_SLEEP);
                this.playClickSound();
            }
            return true;
        }
        if (button == 0 && this.isUpgradeButtonHovered(mouseX, mouseY)) {
            if (this.handler.getLevel() < FurnaceBoatMod.MAX_LEVEL && this.client != null
                    && this.client.interactionManager != null) {
                this.client.interactionManager.clickButton(this.handler.syncId, BoatWorkshopScreenHandler.BUTTON_UPGRADE);
                this.playClickSound();
            }
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void playClickSound() {
        if (this.client != null) {
            this.client.getSoundManager().play(PositionedSoundInstance.master(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
    }

    private boolean isBedButtonHovered(double mouseX, double mouseY) {
        return isInside((int) mouseX - this.x, (int) mouseY - this.y,
                BED_BTN_X, BED_BTN_Y, BED_BTN_W, BED_BTN_H);
    }

    private boolean isUpgradeButtonHovered(double mouseX, double mouseY) {
        return isInside((int) mouseX - this.x, (int) mouseY - this.y,
                UPGRADE_BTN_X, UPGRADE_BTN_Y, UPGRADE_BTN_W, UPGRADE_BTN_H);
    }

    private static boolean isInside(int pointX, int pointY, int x, int y, int width, int height) {
        return pointX >= x && pointX < x + width && pointY >= y && pointY < y + height;
    }

    private void drawCenteredText(DrawContext context, Text text, int centerX, int y) {
        int width = this.textRenderer.getWidth(text);
        context.drawText(this.textRenderer, text, centerX - width / 2, y, LOCK_MESSAGE_COLOR, true);
    }

    private static void drawLock(DrawContext context, int cx, int cy) {
        final int dark = 0xFF2B2B2B;
        final int gold = 0xFFE0A72E;
        final int goldLight = 0xFFFFE07A;
        final int goldDark = 0xFFB07C1C;
        final int keyhole = 0xFF4A3512;

        // Shackle (U-shape)
        context.fill(cx - 5, cy - 9, cx + 5, cy - 7, dark);
        context.fill(cx - 5, cy - 9, cx - 3, cy - 1, dark);
        context.fill(cx + 3, cy - 9, cx + 5, cy - 1, dark);
        // Body
        context.fill(cx - 8, cy - 3, cx + 8, cy + 9, dark);
        context.fill(cx - 7, cy - 2, cx + 7, cy + 8, gold);
        context.fill(cx - 6, cy - 1, cx + 6, cy, goldLight);
        context.fill(cx - 7, cy - 2, cx - 6, cy + 8, goldLight);
        context.fill(cx - 7, cy + 7, cx + 7, cy + 8, goldDark);
        context.fill(cx + 6, cy - 2, cx + 7, cy + 8, goldDark);
        // Keyhole
        context.fill(cx - 1, cy + 1, cx + 1, cy + 4, keyhole);
        context.fill(cx - 1, cy + 3, cx + 2, cy + 5, keyhole);
    }
}
