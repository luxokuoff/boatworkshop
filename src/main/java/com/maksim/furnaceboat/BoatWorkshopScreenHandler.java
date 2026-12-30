package com.maksim.furnaceboat;

import net.minecraft.block.BedBlock;
import net.minecraft.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.entity.mob.HostileEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.inventory.CraftingInventory;
import net.minecraft.inventory.CraftingResultInventory;
import net.minecraft.inventory.Inventory;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.packet.s2c.play.ScreenHandlerSlotUpdateS2CPacket;
import net.minecraft.recipe.CraftingRecipe;
import net.minecraft.recipe.RecipeEntry;
import net.minecraft.recipe.RecipeType;
import net.minecraft.recipe.SmeltingRecipe;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.recipe.input.SingleStackRecipeInput;
import net.minecraft.screen.ArrayPropertyDelegate;
import net.minecraft.screen.PropertyDelegate;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.CraftingResultSlot;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Optional;

public class BoatWorkshopScreenHandler extends ScreenHandler {
    public static final int RESULT_SLOT = 0;
    public static final int CRAFT_START = 1;
    public static final int CRAFT_END = 10;
    public static final int FURNACE_INPUT = 10;
    public static final int FURNACE_FUEL = 11;
    public static final int FURNACE_OUTPUT = 12;
    public static final int CHEST_START = 13;
    public static final int CHEST_END = 40;
    public static final int INV_START = 40;
    public static final int INV_END = 76;
    public static final int HOTBAR_START = 67;

    public static final int BUTTON_SLEEP = 0;
    public static final int BUTTON_UPGRADE = 1;

    private static final int PROP_BURN_TIME = 0;
    private static final int PROP_FUEL_TIME = 1;
    private static final int PROP_COOK_TIME = 2;
    private static final int PROP_COOK_TIME_TOTAL = 3;
    private static final int PROP_LEVEL = 4;
    private static final int PROP_POS_TABLE = 5;
    private static final int PROP_POS_FURNACE = 6;
    private static final int PROP_POS_CHEST = 7;
    private static final int PROP_POS_BED = 8;
    private static final int PROP_BOAT_TYPE = 9;
    private static final int PROPERTY_COUNT = 10;

    private final PlayerEntity player;
    @Nullable
    private final BoatEntity boat;
    private final CraftingInventory craftingInventory;
    private final CraftingResultInventory resultInventory = new CraftingResultInventory();
    private final SimpleInventory furnaceInventory = new SimpleInventory(3);
    private final Inventory chestInventory;
    private final PropertyDelegate properties = new ArrayPropertyDelegate(PROPERTY_COUNT);

    /**
     * Client-side constructor used by {@link net.minecraft.screen.ScreenHandlerType#create}.
     */
    public BoatWorkshopScreenHandler(int syncId, PlayerInventory playerInventory) {
        this(syncId, playerInventory, null);
    }

    public BoatWorkshopScreenHandler(int syncId, PlayerInventory playerInventory, @Nullable BoatEntity boat) {
        super(FurnaceBoatMod.BOAT_WORKSHOP, syncId);
        this.player = playerInventory.player;
        this.boat = boat;
        this.craftingInventory = new CraftingInventory(this, 3, 3);

        int posTable = 0;
        int posFurnace = 0;
        int posChest = 0;
        int posBed = 0;
        int boatType = 0;
        int level = FurnaceBoatMod.MIN_LEVEL;
        if (boat != null) {
            FurnaceBoatMod.ensurePartPositions(boat);
            posTable = FurnaceBoatMod.getPartPosition(boat, FurnaceBoatMod.PART_TABLE);
            posFurnace = FurnaceBoatMod.getPartPosition(boat, FurnaceBoatMod.PART_FURNACE);
            posChest = FurnaceBoatMod.getPartPosition(boat, FurnaceBoatMod.PART_CHEST);
            posBed = FurnaceBoatMod.getPartPosition(boat, FurnaceBoatMod.PART_BED);
            level = FurnaceBoatMod.getBoatLevel(boat);
            boatType = boat.getVariant().ordinal();
        }
        this.chestInventory = boat != null && posChest > 0
                ? new BoatChestInventory(boat)
                : new SimpleInventory(FurnaceBoatMod.CHEST_SIZE);

        this.properties.set(PROP_LEVEL, level);
        this.properties.set(PROP_POS_TABLE, posTable);
        this.properties.set(PROP_POS_FURNACE, posFurnace);
        this.properties.set(PROP_POS_CHEST, posChest);
        this.properties.set(PROP_POS_BED, posBed);
        this.properties.set(PROP_BOAT_TYPE, boatType);
        this.properties.set(PROP_COOK_TIME_TOTAL, 200);

        // Crafting output
        this.addSlot(new CraftingResultSlot(playerInventory.player, this.craftingInventory, this.resultInventory,
                0, 108, 35));

        // 3x3 crafting grid
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                this.addSlot(new Slot(this.craftingInventory, col + row * 3, 16 + col * 18, 17 + row * 18) {
                    @Override
                    public boolean canInsert(ItemStack stack) {
                        return isTableUsable();
                    }
                });
            }
        }

        // Furnace input
        this.addSlot(new Slot(this.furnaceInventory, 0, 148, 17) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return isFurnaceUsable();
            }
        });

        // Furnace fuel
        this.addSlot(new Slot(this.furnaceInventory, 1, 148, 53) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return isFurnaceUsable() && AbstractFurnaceBlockEntity.canUseAsFuel(stack);
            }
        });

        // Furnace output
        this.addSlot(new Slot(this.furnaceInventory, 2, 196, 35) {
            @Override
            public boolean canInsert(ItemStack stack) {
                return false;
            }

            @Override
            public boolean canTakeItems(PlayerEntity playerEntity) {
                return isFurnaceUsable();
            }
        });

        // Chest storage (3x9)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(this.chestInventory, col + row * 9, 29 + col * 18, 89 + row * 18) {
                    @Override
                    public boolean canInsert(ItemStack stack) {
                        return isChestUsable();
                    }

                    @Override
                    public boolean canTakeItems(PlayerEntity playerEntity) {
                        return isChestUsable();
                    }
                });
            }
        }

        // Player main inventory
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 29 + col * 18, 178 + row * 18));
            }
        }

        // Player hotbar
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, 29 + col * 18, 235));
        }

        this.addProperties(this.properties);
    }

    // ------------------------------------------------------------------
    // Level / installed parts (synced properties)
    // ------------------------------------------------------------------

    public int getLevel() {
        return MathHelper.clamp(this.properties.get(PROP_LEVEL), FurnaceBoatMod.MIN_LEVEL, FurnaceBoatMod.MAX_LEVEL);
    }

    public int getTablePosition() {
        return this.properties.get(PROP_POS_TABLE);
    }

    public int getFurnacePosition() {
        return this.properties.get(PROP_POS_FURNACE);
    }

    public int getChestPosition() {
        return this.properties.get(PROP_POS_CHEST);
    }

    public int getBedPosition() {
        return this.properties.get(PROP_POS_BED);
    }

    /** Wood type of the boat, synced so the client can show the right upgrade requirements. */
    public BoatEntity.Type getBoatType() {
        return BoatEntity.Type.getType(this.properties.get(PROP_BOAT_TYPE));
    }

    public boolean isTableInstalled() {
        return this.getTablePosition() > 0;
    }

    public boolean isFurnaceInstalled() {
        return this.getFurnacePosition() > 0;
    }

    public boolean isChestInstalled() {
        return this.getChestPosition() > 0;
    }

    public boolean isBedInstalled() {
        return this.getBedPosition() > 0;
    }

    public boolean isTableUsable() {
        return this.isTableInstalled() && this.getTablePosition() <= this.getLevel();
    }

    public boolean isFurnaceUsable() {
        return this.isFurnaceInstalled() && this.getFurnacePosition() <= this.getLevel();
    }

    public boolean isChestUsable() {
        return this.isChestInstalled() && this.getChestPosition() <= this.getLevel();
    }

    public boolean isBedUsable() {
        return this.isBedInstalled() && this.getBedPosition() <= this.getLevel();
    }

    public float getCookProgress() {
        int cook = this.properties.get(PROP_COOK_TIME);
        int total = this.properties.get(PROP_COOK_TIME_TOTAL);
        return total > 0 ? MathHelper.clamp((float) cook / (float) total, 0.0F, 1.0F) : 0.0F;
    }

    public float getBurnProgress() {
        int burn = this.properties.get(PROP_BURN_TIME);
        int fuel = this.properties.get(PROP_FUEL_TIME);
        return fuel > 0 ? MathHelper.clamp((float) burn / (float) fuel, 0.0F, 1.0F) : 0.0F;
    }

    private boolean isSmeltable(ItemStack stack) {
        if (stack.isEmpty() || !(this.player.getWorld() instanceof World world)) {
            return false;
        }
        return world.getRecipeManager()
                .getFirstMatch(RecipeType.SMELTING, new SingleStackRecipeInput(stack), world)
                .isPresent();
    }

    private static boolean canAcceptRecipeOutput(ItemStack recipeResult, ItemStack output) {
        if (recipeResult.isEmpty()) {
            return false;
        }
        if (output.isEmpty()) {
            return true;
        }
        if (!ItemStack.areItemsAndComponentsEqual(output, recipeResult)) {
            return false;
        }
        return output.getCount() < Math.min(output.getMaxCount(), recipeResult.getMaxCount());
    }

    /**
     * Called every server tick for the player who has this screen open.
     */
    public void serverTick() {
        if (!(this.player instanceof ServerPlayerEntity serverPlayer)) {
            return;
        }
        World world = serverPlayer.getWorld();
        if (world.isClient) {
            return;
        }
        if (this.boat != null && !this.boat.isAlive()) {
            return;
        }

        boolean changed = false;
        int burnTime = this.properties.get(PROP_BURN_TIME);
        int cookTime = this.properties.get(PROP_COOK_TIME);

        if (!isFurnaceUsable()) {
            if (burnTime != 0) {
                this.properties.set(PROP_BURN_TIME, 0);
                this.properties.set(PROP_FUEL_TIME, 0);
                this.properties.set(PROP_COOK_TIME, 0);
                changed = true;
            }
            if (changed) {
                this.sendContentUpdates();
            }
            return;
        }

        if (burnTime > 0) {
            burnTime--;
            this.properties.set(PROP_BURN_TIME, burnTime);
            changed = true;
        }

        ItemStack input = this.furnaceInventory.getStack(0);
        ItemStack fuel = this.furnaceInventory.getStack(1);
        ItemStack output = this.furnaceInventory.getStack(2);

        ItemStack recipeResult = ItemStack.EMPTY;
        int recipeCookTime = 200;

        if (!input.isEmpty()) {
            Optional<RecipeEntry<SmeltingRecipe>> optional = world.getRecipeManager()
                    .getFirstMatch(RecipeType.SMELTING, new SingleStackRecipeInput(input), world);
            if (optional.isPresent()) {
                SmeltingRecipe recipe = optional.get().value();
                recipeResult = recipe.getResult(world.getRegistryManager());
                recipeCookTime = Math.max(1, recipe.getCookingTime());
            }
        }

        boolean canSmelt = canAcceptRecipeOutput(recipeResult, output);

        if (burnTime == 0 && canSmelt && !fuel.isEmpty()) {
            int fuelTime = AbstractFurnaceBlockEntity.createFuelTimeMap().getOrDefault(fuel.getItem(), 0);
            if (fuelTime > 0) {
                burnTime = fuelTime;
                this.properties.set(PROP_BURN_TIME, burnTime);
                this.properties.set(PROP_FUEL_TIME, fuelTime);

                Item remainder = fuel.getItem().getRecipeRemainder();
                fuel.decrement(1);
                if (fuel.isEmpty() && remainder != null) {
                    this.furnaceInventory.setStack(1, new ItemStack(remainder));
                }
                changed = true;
            }
        }

        if (burnTime > 0) {
            if (canSmelt) {
                this.properties.set(PROP_COOK_TIME_TOTAL, recipeCookTime);
                cookTime++;
                if (cookTime >= recipeCookTime) {
                    cookTime = 0;
                    if (output.isEmpty()) {
                        this.furnaceInventory.setStack(2, recipeResult.copy());
                    } else {
                        output.increment(1);
                    }
                    input.decrement(1);
                }
                this.properties.set(PROP_COOK_TIME, cookTime);
                changed = true;
            } else if (cookTime != 0) {
                this.properties.set(PROP_COOK_TIME, 0);
                changed = true;
            }
        } else if (cookTime != 0) {
            this.properties.set(PROP_COOK_TIME, 0);
            changed = true;
        }

        // The level 4-5 chimney smokes while the furnace is burning
        if (this.boat != null && burnTime > 0 && FurnaceBoatMod.getBoatLevel(this.boat) >= 4) {
            FurnaceBoatMod.puffSmoke(this.boat, (int) world.getTime());
        }

        if (changed) {
            this.sendContentUpdates();
        }
    }

    private boolean handleUpgrade(ServerPlayerEntity serverPlayer) {
        if (this.boat == null || !this.canUse(serverPlayer)) {
            return false;
        }
        int level = FurnaceBoatMod.getBoatLevel(this.boat);
        if (level >= FurnaceBoatMod.MAX_LEVEL) {
            serverPlayer.sendMessage(Text.translatable("message.furnaceboat.upgrade_max").formatted(Formatting.GRAY), true);
            return true;
        }
        List<FurnaceBoatMod.UpgradeRequirement> requirements =
                FurnaceBoatMod.getUpgradeRequirements(level, this.boat.getVariant());
        if (requirements.isEmpty()) {
            return false;
        }
        boolean missing = false;
        for (FurnaceBoatMod.UpgradeRequirement requirement : requirements) {
            if (FurnaceBoatMod.countMatching(serverPlayer, requirement) < requirement.count()) {
                missing = true;
                break;
            }
        }
        if (missing && !serverPlayer.isCreative()) {
            serverPlayer.sendMessage(Text.translatable("message.furnaceboat.upgrade_need").formatted(Formatting.RED), false);
            for (FurnaceBoatMod.UpgradeRequirement requirement : requirements) {
                int have = FurnaceBoatMod.countMatching(serverPlayer, requirement);
                boolean enough = have >= requirement.count();
                serverPlayer.sendMessage(Text.translatable("message.furnaceboat.upgrade_need_line",
                                requirement.getName(), have, requirement.count())
                        .formatted(enough ? Formatting.GREEN : Formatting.RED), false);
            }
            return true;
        }
        if (!serverPlayer.isCreative()) {
            for (FurnaceBoatMod.UpgradeRequirement requirement : requirements) {
                FurnaceBoatMod.removeMatching(serverPlayer, requirement, requirement.count());
            }
        }

        int newLevel = level + 1;
        FurnaceBoatMod.setBoatLevel(this.boat, newLevel);
        this.properties.set(PROP_LEVEL, newLevel);
        this.boat.calculateDimensions();
        FurnaceBoatMod.syncBoatState(this.boat);

        ServerWorld world = serverPlayer.getServerWorld();
        world.playSound(null, this.boat.getBlockPos(), SoundEvents.ENTITY_PLAYER_LEVELUP,
                SoundCategory.PLAYERS, 1.0F, 1.0F);
        serverPlayer.sendMessage(Text.translatable("message.furnaceboat.upgraded", newLevel).formatted(Formatting.GOLD), false);
        serverPlayer.sendMessage(Text.translatable("message.furnaceboat.upgraded_hint_" + newLevel).formatted(Formatting.GRAY), false);
        this.sendContentUpdates();
        return true;
    }

    @Override
    public boolean onButtonClick(PlayerEntity player, int id) {
        if (this.boat == null || !(player instanceof ServerPlayerEntity serverPlayer)) {
            return false;
        }
        if (id == BUTTON_UPGRADE) {
            return this.handleUpgrade(serverPlayer);
        }
        if (id != BUTTON_SLEEP) {
            return false;
        }
        if (!this.isBedUsable() || !this.canUse(player)) {
            return false;
        }

        ServerWorld world = serverPlayer.getServerWorld();
        if (!BedBlock.isBedWorking(world)) {
            serverPlayer.sendMessage(Text.translatable("message.furnaceboat.bed_wrong_dimension").formatted(Formatting.RED), true);
            return true;
        }

        // Like a vanilla bed: the spawn point is always set, even if it is not possible to sleep right now.
        serverPlayer.setSpawnPoint(world.getRegistryKey(), this.boat.getBlockPos(), serverPlayer.getYaw(), false, true);

        if (world.isDay()) {
            serverPlayer.sendMessage(PlayerEntity.SleepFailureReason.NOT_POSSIBLE_NOW.getMessage(), true);
            return true;
        }

        if (!serverPlayer.isCreative()) {
            Vec3d center = Vec3d.ofBottomCenter(this.boat.getBlockPos());
            List<HostileEntity> monsters = world.getEntitiesByClass(
                    HostileEntity.class,
                    new Box(center.x - 8.0, center.y - 5.0, center.z - 8.0, center.x + 8.0, center.y + 5.0, center.z + 8.0),
                    entity -> entity.isAngryAt(serverPlayer)
            );
            if (!monsters.isEmpty()) {
                serverPlayer.sendMessage(PlayerEntity.SleepFailureReason.NOT_SAFE.getMessage(), true);
                return true;
            }
        }

        // Skip the night and clear bad weather, just like sleeping in a real bed.
        if (world.getGameRules().getBoolean(GameRules.DO_DAYLIGHT_CYCLE)) {
            long time = world.getTimeOfDay() + 24000L;
            world.setTimeOfDay(time - time % 24000L);
        }
        if (world.getGameRules().getBoolean(GameRules.DO_WEATHER_CYCLE) && world.isRaining()) {
            world.resetWeather();
        }

        serverPlayer.sendMessage(Text.translatable("message.furnaceboat.slept").formatted(Formatting.GOLD), false);
        world.playSound(null, this.boat.getBlockPos(), SoundEvents.ENTITY_PLAYER_LEVELUP,
                SoundCategory.PLAYERS, 0.5F, 1.2F);
        serverPlayer.closeHandledScreen();
        return true;
    }

    private void updateResult() {
        if (!(this.player instanceof ServerPlayerEntity serverPlayer)) {
            return;
        }
        World world = serverPlayer.getWorld();
        if (world.isClient) {
            return;
        }

        ItemStack result = ItemStack.EMPTY;
        if (isTableUsable()) {
            CraftingRecipeInput input = this.craftingInventory.createRecipeInput();
            Optional<RecipeEntry<CraftingRecipe>> optional = world.getServer().getRecipeManager()
                    .getFirstMatch(RecipeType.CRAFTING, input, world);
            if (optional.isPresent()) {
                RecipeEntry<CraftingRecipe> entry = optional.get();
                if (this.resultInventory.shouldCraftRecipe(world, serverPlayer, entry)) {
                    ItemStack crafted = entry.value().craft(input, world.getRegistryManager());
                    if (crafted.isItemEnabled(world.getEnabledFeatures())) {
                        result = crafted;
                    }
                }
            }
        }

        this.resultInventory.setStack(0, result);
        this.setPreviousTrackedSlot(RESULT_SLOT, result);
        serverPlayer.networkHandler.sendPacket(new ScreenHandlerSlotUpdateS2CPacket(
                this.syncId, this.nextRevision(), RESULT_SLOT, result));
    }

    @Override
    public void onContentChanged(Inventory inventory) {
        super.onContentChanged(inventory);
        if (inventory == this.craftingInventory) {
            this.updateResult();
        }
    }

    @Override
    public boolean canUse(PlayerEntity player) {
        if (this.boat == null) {
            return true;
        }
        return this.boat.isAlive() && player.squaredDistanceTo(this.boat) <= 64.0;
    }

    @Override
    public ItemStack quickMove(PlayerEntity player, int slot) {
        ItemStack result = ItemStack.EMPTY;
        Slot slotObject = this.slots.get(slot);
        if (slotObject != null && slotObject.hasStack()) {
            ItemStack stack = slotObject.getStack();
            result = stack.copy();

            if (slot == RESULT_SLOT) {
                if (!isTableUsable() || !this.insertItem(stack, INV_START, INV_END, true)) {
                    return ItemStack.EMPTY;
                }
                slotObject.onQuickTransfer(stack, result);
            } else if (slot == FURNACE_OUTPUT) {
                if (!isFurnaceUsable() || !this.insertItem(stack, INV_START, INV_END, true)) {
                    return ItemStack.EMPTY;
                }
                slotObject.onQuickTransfer(stack, result);
            } else if (slot >= CHEST_START && slot < CHEST_END) {
                if (!isChestUsable() || !this.insertItem(stack, INV_START, INV_END, true)) {
                    return ItemStack.EMPTY;
                }
                slotObject.onQuickTransfer(stack, result);
            } else if (slot >= INV_START && slot < INV_END) {
                boolean moved = false;
                if (isChestUsable()) {
                    moved = this.insertItem(stack, CHEST_START, CHEST_END, false);
                }
                if (!moved && isTableUsable()) {
                    moved = this.insertItem(stack, CRAFT_START, CRAFT_END, false);
                }
                if (!moved && isFurnaceUsable()) {
                    if (isSmeltable(stack)) {
                        moved = this.insertItem(stack, FURNACE_INPUT, FURNACE_INPUT + 1, false);
                    }
                    if (!moved && AbstractFurnaceBlockEntity.canUseAsFuel(stack)) {
                        moved = this.insertItem(stack, FURNACE_FUEL, FURNACE_FUEL + 1, false);
                    }
                }
                if (!moved) {
                    if (slot < HOTBAR_START) {
                        if (!this.insertItem(stack, HOTBAR_START, INV_END, false)) {
                            return ItemStack.EMPTY;
                        }
                    } else if (!this.insertItem(stack, INV_START, HOTBAR_START, false)) {
                        return ItemStack.EMPTY;
                    }
                }
            } else {
                if (!this.insertItem(stack, INV_START, INV_END, false)) {
                    return ItemStack.EMPTY;
                }
            }

            if (stack.isEmpty()) {
                slotObject.setStack(ItemStack.EMPTY);
            } else {
                slotObject.markDirty();
            }

            if (stack.getCount() == result.getCount()) {
                return ItemStack.EMPTY;
            }

            slotObject.onTakeItem(player, stack);
        }
        return result;
    }

    @Override
    public void onClosed(PlayerEntity player) {
        super.onClosed(player);
        if (this.boat == null || player.getWorld().isClient) {
            return;
        }
        for (int i = 0; i < this.craftingInventory.size(); i++) {
            ItemStack stack = this.craftingInventory.getStack(i);
            if (!stack.isEmpty()) {
                player.getInventory().offerOrDrop(stack);
            }
        }
        this.craftingInventory.clear();
        for (int i = 0; i < this.furnaceInventory.size(); i++) {
            ItemStack stack = this.furnaceInventory.getStack(i);
            if (!stack.isEmpty()) {
                player.getInventory().offerOrDrop(stack);
            }
        }
        this.furnaceInventory.clear();
        this.resultInventory.clear();
    }
}
