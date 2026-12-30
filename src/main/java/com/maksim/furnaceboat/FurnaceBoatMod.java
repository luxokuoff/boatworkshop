package com.maksim.furnaceboat;

import com.mojang.serialization.Codec;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityDimensions;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.entity.vehicle.ChestBoatEntity;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.item.BannerItem;
import net.minecraft.item.BedItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.resource.featuretoggle.FeatureFlags;
import net.minecraft.screen.ScreenHandlerType;
import net.minecraft.screen.SimpleNamedScreenHandlerFactory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Style;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameRules;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;

public class FurnaceBoatMod implements ModInitializer {
    public static final String MOD_ID = "furnaceboat";
    public static final String FURNACE_TAG = "furnaceboat_furnace";
    public static final String TABLE_TAG = "furnaceboat_table";
    public static final String BED_TAG = "furnaceboat_bed";
    public static final String CHEST_TAG = "furnaceboat_chest";
    public static final int CHEST_SIZE = 27;

    // Part ids used in the installation order (pos_N_<part> command tags)
    public static final String PART_TABLE = "table";
    public static final String PART_FURNACE = "furnace";
    public static final String PART_CHEST = "chest";
    public static final String PART_BED = "bed";

    // Part indices used in the synced state (do not reorder)
    public static final int PART_INDEX_TABLE = 0;
    public static final int PART_INDEX_FURNACE = 1;
    public static final int PART_INDEX_CHEST = 2;
    public static final int PART_INDEX_BED = 3;

    private static final String[] PARTS = {PART_TABLE, PART_FURNACE, PART_CHEST, PART_BED};
    // Order used to assign positions for boats created before the upgrade system
    private static final String[] LEGACY_ORDER = {PART_TABLE, PART_FURNACE, PART_CHEST, PART_BED};

    public static final int MIN_LEVEL = 1;
    public static final int MAX_LEVEL = 5;
    public static final int UPGRADE_COST = 3;

    // Minimum level at which a bed may be installed on the boat
    public static final int BED_MIN_LEVEL = 2;

    // Ship model layout (world pixels, 16 px = 1 block, +x = bow, +z = port/left side, y = px above waterline).
    // Levels 2-5 use dedicated voxel ship models (see ShipModels on the client).

    private static final float BASE_BOAT_WIDTH = 1.375F;
    private static final float BASE_BOAT_HEIGHT = 0.5625F;

    // Hitbox widths/heights by level: vanilla at level 1, 2x2 at levels 2-3, hull-fitted 3.25x2 at levels 4-5.
    // The 3.25x6.5 footprint is applied by the oriented bounding box in EntityDimensionsMixin.
    private static final float[] LEVEL_WIDTHS = {0.0F, BASE_BOAT_WIDTH, BASE_BOAT_WIDTH * 1.45F,
            BASE_BOAT_WIDTH * 1.45F, 3.25F, 3.25F};
    // Levels 4-5 keep the vanilla-like physics height (so the boat floats with a stable waterline) while the
    // oriented interaction hitbox (see EntityDimensionsMixin) is SHIP_BOX_HEIGHT tall.
    private static final float[] LEVEL_HEIGHTS = {0.0F, BASE_BOAT_HEIGHT, BASE_BOAT_HEIGHT * 1.1F,
            BASE_BOAT_HEIGHT * 1.1F, BASE_BOAT_HEIGHT, BASE_BOAT_HEIGHT};

    // Deck height (px above waterline) and part scale for each level.
    // Level 1 uses the vanilla boat deck (see renderer); levels 2-5 match ShipModels.
    public static final float[] LEVEL_DECK_PX = {0.0F, 3.0F, 4.0F, 5.0F, 12.0F, 12.0F};
    public static final float[] LEVEL_PART_SCALE = {0.0F, 1.0F, 1.0F, 1.0F, 2.0F, 2.0F};

    // Part layout in world pixels relative to the boat centre (1 px = 1/16 block).
    // Indexed as [level][part index] (PART_INDEX_*).
    private static final float[][] PART_X = {
            {0.0F, 0.0F, 0.0F, 0.0F},
            {0.0F, 0.0F, 0.0F, 0.0F},
            {4.0F, 4.0F, -7.0F, -6.5F},
            {8.0F, 8.0F, -8.0F, -7.0F},
            {26.0F, 26.0F, -10.0F, -20.0F},
            {26.0F, 26.0F, -10.0F, -20.0F}
    };
    private static final float[][] PART_Z = {
            {0.0F, 0.0F, 0.0F, 0.0F},
            {0.0F, 0.0F, 0.0F, 0.0F},
            {-4.5F, 4.5F, 4.5F, -3.0F},
            {-4.0F, 4.0F, 4.0F, -3.0F},
            {-14.0F, 14.0F, 14.0F, -14.0F},
            {-14.0F, 14.0F, 14.0F, -14.0F}
    };
    public static final float BED_HEIGHT = 3.0F;
    // Deck surface height in model pixels (vanilla boat deck is at 3, bamboo raft deck is at -2.1)
    public static final float BOAT_DECK_Y = 3.0F;
    public static final float RAFT_DECK_Y = -2.1F;

    // --- Level 4/5 mini-frigate geometry (blocks unless noted) ---
    // The ship model is built with y = 0 at the waterline; the boat entity origin sits SHIP_WATERLINE_OFFSET
    // blocks below the waterline (same as the vanilla boat model offset), so world y = boatY + offset + px/16.
    public static final float SHIP_WATERLINE_OFFSET = 0.375F;
    // Interaction hitbox, fitted to the frigate model (ShipModels): the hull spans x = -50..+53 px
    // (stern rail .. stem post) and z = -25..+25 px (cap rails), i.e. about 3.25 blocks wide and
    // 6.44 blocks long, 2 blocks tall. The oars, mast and flag stick out of it, as they should.
    public static final double SHIP_BOX_HALF_WIDTH = 26.0 / 16.0;
    public static final double SHIP_BOX_HALF_LEN = 51.5 / 16.0;
    /** The model is not symmetric along X: its centre sits 1.5 px (0.094 blocks) toward the bow. */
    public static final double SHIP_BOX_CENTER_FWD = 1.5 / 16.0;
    public static final double SHIP_BOX_HEIGHT = 2.0;
    /**
     * Farthest a corner of the axis-aligned ship hitbox can stick out sideways (the hull diagonal):
     * sqrt(3.22^2 + 1.625^2) = 3.61 blocks at 45 degrees. Used to keep the ladder reachable at any heading.
     */
    public static final double SHIP_BOX_MAX_LATERAL = Math.hypot(SHIP_BOX_HALF_LEN, SHIP_BOX_HALF_WIDTH);
    public static final float SHIP_DECK_PX = 12.0F;
    public static final float SHIP_QUARTERDECK_PX = 20.0F;
    public static final float SHIP_MAIN_DECK_MIN_X = -36.0F / 16.0F;
    public static final float SHIP_MAIN_DECK_MAX_X = 46.0F / 16.0F;
    public static final float SHIP_MAIN_DECK_HALF_Z = 26.0F / 16.0F;
    public static final float SHIP_QUARTER_DECK_MIN_X = -48.0F / 16.0F;
    public static final float SHIP_QUARTER_DECK_MAX_X = -37.0F / 16.0F;
    public static final float SHIP_QUARTER_DECK_HALF_Z = 26.0F / 16.0F;
    // Seats (index 0 = driver at the helm on the quarterdeck, 1..4 = passengers in a row along the centre line)
    public static final float[] SHIP_SEAT_FWD_PX = {-42.0F, -26.0F, -12.0F, 2.0F, 16.0F};
    public static final float[] SHIP_SEAT_Y_PX = {20.0F, 12.0F, 12.0F, 12.0F, 12.0F};
    // Ladder on the starboard side (model z = -27 px -> local lateral about -1.7 blocks)
    public static final float SHIP_LADDER_LAT = -1.70F;
    public static final float SHIP_LADDER_HALF_LEN = 0.60F;
    // The ladder reach is measured from the ship centre, so it has to cover the widest sideways
    // reach of the axis-aligned hitbox (SHIP_BOX_MAX_LATERAL) plus the player's half-width.
    public static final float SHIP_LADDER_ZONE_MIN_LAT = -(float) SHIP_BOX_MAX_LATERAL - 0.8F;
    public static final float SHIP_LADDER_ZONE_MAX_LAT = -1.35F;
    public static final float SHIP_LADDER_ZONE_HALF_LEN = 1.0F;
    public static final float SHIP_LADDER_ZONE_MIN_Y = -2.0F;
    public static final float SHIP_LADDER_ZONE_MAX_Y = 1.3F;
    public static final double SHIP_CLIMB_SPEED = 0.12;
    /** How far (px) a deck rider may lag behind the server ship before being released. */
    public static final float DECK_NET_TOLERANCE_PX = 12.0F;
    // Chimney smoke origin (above the furnace; the furnace sits on the starboard side, lat = -z)
    public static final float SHIP_CHIMNEY_FWD_PX = 28.0F;
    public static final float SHIP_CHIMNEY_LAT_PX = -14.0F;
    public static final float SHIP_CHIMNEY_TOP_PX = 37.0F;

    // Remembers which bed item was installed so the same colour drops when the boat is broken
    public static final String BED_ITEM_TAG_PREFIX = "furnaceboat_beditem_";

    public static float getPartX(int level, int partIndex) {
        int clamped = Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
        return PART_X[clamped][partIndex];
    }

    public static float getPartZ(int level, int partIndex) {
        int clamped = Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
        return PART_Z[clamped][partIndex];
    }

    private static final String LEVEL_TAG_PREFIX = "furnaceboat_level_";
    private static final String POSITION_TAG_PREFIX = "furnaceboat_pos_";

    /**
     * Client-side override for {@link #resolveState(BoatEntity)}. Set by the client initializer
     * to read the synced state; stays null on a dedicated server.
     */
    @Nullable
    private static ToIntFunction<BoatEntity> clientStateProvider;

    private static final Codec<DefaultedList<ItemStack>> CHEST_CODEC = Codec.list(ItemStack.OPTIONAL_CODEC).xmap(
            list -> {
                DefaultedList<ItemStack> stacks = DefaultedList.ofSize(CHEST_SIZE, ItemStack.EMPTY);
                for (int i = 0; i < Math.min(list.size(), CHEST_SIZE); i++) {
                    stacks.set(i, list.get(i));
                }
                return stacks;
            },
            List::copyOf
    );

    /** Persistent chest contents for a boat. */
    public static final AttachmentType<DefaultedList<ItemStack>> CHEST_INVENTORY =
            AttachmentRegistry.<DefaultedList<ItemStack>>create(
                    Identifier.of(MOD_ID, "chest_inventory"),
                    builder -> builder
                            .initializer(() -> DefaultedList.ofSize(CHEST_SIZE, ItemStack.EMPTY))
                            .persistent(CHEST_CODEC)
            );

    /** World time until which the level 4/5 chimney emits smoke (in-memory only). */
    public static final AttachmentType<Integer> SMOKE_UNTIL =
            AttachmentRegistry.<Integer>create(
                    Identifier.of(MOD_ID, "smoke_until"),
                    builder -> builder.initializer(() -> 0)
            );

    public static final ScreenHandlerType<BoatWorkshopScreenHandler> BOAT_WORKSHOP = Registry.register(
            Registries.SCREEN_HANDLER,
            Identifier.of(MOD_ID, "boat_workshop"),
            new ScreenHandlerType<>(BoatWorkshopScreenHandler::new, FeatureFlags.VANILLA_FEATURES)
    );

    // --- Server-side ship state (all maps are touched on the server thread only) ---
    /** Big ships (level 4-5) that may be emitting chimney smoke. */
    private static final Set<BoatEntity> ACTIVE_SHIPS = Collections.newSetFromMap(new WeakHashMap<>());
    /** Players currently standing on a big ship deck: UUID -> ship. */
    private static final Map<UUID, BoatEntity> DECK_RIDERS = new HashMap<>();
    /** Players climbing the ship ladder: UUID -> climb state. */
    private static final Map<UUID, ClimbState> CLIMBERS = new HashMap<>();
    /** Last input received from each client (jump / forward keys). */
    private static final Map<UUID, BoatInput> INPUTS = new HashMap<>();
    /** Players that got the "hold jump to climb" hint recently (tick timestamp). */
    private static final Map<UUID, Long> LAST_HINT_TICK = new HashMap<>();
    /** Client-side: the local player is held on the deck of the ship with this entity id (-1 = none). */
    private static volatile int clientDeckBoatId = -1;
    private static volatile UUID clientDeckPlayerUuid;

    private static final class ClimbState {
        final BoatEntity boat;
        double yOffset;

        ClimbState(BoatEntity boat, double yOffset) {
            this.boat = boat;
            this.yOffset = yOffset;
        }
    }

    private record BoatInput(boolean jump, boolean forward, long tick) {
    }

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(BoatStateS2CPayload.ID, BoatStateS2CPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(DeckStateS2CPayload.ID, DeckStateS2CPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(BoatInputC2SPayload.ID, BoatInputC2SPayload.CODEC);

        EntityTrackingEvents.START_TRACKING.register((entity, player) -> {
            if (entity instanceof BoatEntity boat) {
                ServerPlayNetworking.send(player, new BoatStateS2CPayload(boat.getId(), packBoatState(boat)));
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(BoatInputC2SPayload.ID, (payload, context) -> {
            MinecraftServer server = context.server();
            ServerPlayerEntity player = context.player();
            server.execute(() -> {
                UUID uuid = player.getUuid();
                INPUTS.put(uuid, new BoatInput(payload.jump(), payload.forward(), server.getTicks()));
                // The client lets go of the deck (stepped off through the ladder opening / over the bow).
                // Only release the exact ship the client was holding onto: input packets sent while
                // climbing (or before the client learned about the deck state) carry boatId = -1.
                BoatEntity riding = DECK_RIDERS.get(uuid);
                if (!payload.onDeck() && riding != null && payload.boatId() == riding.getId()) {
                    removeDeckRider(uuid, player);
                }
            });
        });

        UseEntityCallback.EVENT.register(FurnaceBoatMod::onUseEntity);

        ServerTickEvents.END_SERVER_TICK.register(FurnaceBoatMod::serverTick);
    }

    // ------------------------------------------------------------------
    // Server tick: workshop screens, chimney smoke, deck riders, ladder climbing
    // ------------------------------------------------------------------

    private static void serverTick(MinecraftServer server) {
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            if (player.currentScreenHandler instanceof BoatWorkshopScreenHandler handler) {
                handler.serverTick();
            }
        }
        for (BoatEntity boat : new ArrayList<>(ACTIVE_SHIPS)) {
            if (boat.isRemoved() || !(boat.getWorld() instanceof ServerWorld)) {
                ACTIVE_SHIPS.remove(boat);
                continue;
            }
            serverTickShip(boat);
        }
        tickDeckRiders(server);
        tickClimbers(server);
    }

    /** Marks the ship for the server tick (chimney smoke). */
    public static void markShipActive(BoatEntity boat) {
        ACTIVE_SHIPS.add(boat);
    }

    public static boolean isDeckRider(PlayerEntity player, BoatEntity boat) {
        return DECK_RIDERS.get(player.getUuid()) == boat
                || (isClientDeckRider(player) && clientDeckBoatId == boat.getId());
    }

    /** @return true if the player is currently climbing the ladder of this ship. */
    public static boolean isClimbing(PlayerEntity player, BoatEntity boat) {
        ClimbState climb = CLIMBERS.get(player.getUuid());
        return climb != null && climb.boat == boat;
    }

    /**
     * Big ships (level 4-5): the hitbox is an axis-aligned box around a rotated hull, so at diagonal
     * headings its corners reach up to {@link #SHIP_BOX_MAX_LATERAL} blocks sideways. Vanilla pushes
     * every entity inside that box away from the ship, which shoved players off the starboard ladder
     * at an angle (the ladder looked unreachable). Only push a player who is really inside the fitted
     * hull, and never push deck riders or climbers (otherwise the ship drifts away from the player
     * standing on it).
     */
    public static boolean shouldSkipShipPush(BoatEntity boat, Entity entity) {
        if (!(entity instanceof PlayerEntity player) || stateLevel(resolveState(boat)) < 4) {
            return false;
        }
        if (isDeckRider(player, boat) || isClimbing(player, boat)) {
            return true;
        }
        double dx = player.getX() - boat.getX();
        double dz = player.getZ() - boat.getZ();
        double fwd = toShipForward(boat.getYaw(), dx, dz) - SHIP_BOX_CENTER_FWD;
        double lat = toShipLateral(boat.getYaw(), dx, dz);
        return Math.abs(fwd) > SHIP_BOX_HALF_LEN || Math.abs(lat) > SHIP_BOX_HALF_WIDTH;
    }

    /**
     * @return true if the player is currently standing on the deck of a level 4-5 ship
     * (the server-side state, or on the client the local player's own deck state).
     */
    public static boolean isDeckRider(PlayerEntity player) {
        return DECK_RIDERS.containsKey(player.getUuid()) || isClientDeckRider(player);
    }

    /** Client-side: remembers which ship the local player is standing on (set from DeckStateS2CPayload). */
    public static void setClientDeckState(@Nullable UUID playerUuid, int boatId) {
        if (playerUuid != null && boatId >= 0) {
            clientDeckBoatId = boatId;
            clientDeckPlayerUuid = playerUuid;
        } else {
            clientDeckBoatId = -1;
            clientDeckPlayerUuid = null;
        }
    }

    public static int getClientDeckBoatId() {
        return clientDeckBoatId;
    }

    public static boolean isClientDeckRider(PlayerEntity player) {
        return clientDeckBoatId >= 0 && player.getUuid().equals(clientDeckPlayerUuid);
    }

    /** Removes the deck rider state of a player (if any) and tells the client. */
    private static void removeDeckRider(UUID uuid, @Nullable ServerPlayerEntity player) {
        if (DECK_RIDERS.remove(uuid) != null && player != null) {
            player.setNoGravity(false);
            ServerPlayNetworking.send(player, new DeckStateS2CPayload(-1));
        }
    }

    /**
     * Keeps players standing on the deck of a level 4-5 ship. The client follows the ship locally;
     * the server only validates that the player is still on the deck and clears the state otherwise.
     */
    private static void tickDeckRiders(MinecraftServer server) {
        Iterator<Map.Entry<UUID, BoatEntity>> it = DECK_RIDERS.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, BoatEntity> entry = it.next();
            UUID uuid = entry.getKey();
            BoatEntity boat = entry.getValue();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(uuid);
            boolean remove = player == null || boat == null || boat.isRemoved() || player.isRemoved()
                    || player.hasVehicle() || player.isSpectator() || !player.isAlive()
                    || player.getWorld() != boat.getWorld() || getBoatLevel(boat) < 4;
            if (!remove) {
                double dx = player.getX() - boat.getX();
                double dz = player.getZ() - boat.getZ();
                float fwdPx = (float) (toShipForward(boat.getYaw(), dx, dz) * 16.0);
                float latPx = (float) (toShipLateral(boat.getYaw(), dx, dz) * 16.0);
                // The client copy of the ship may lag behind the server one by a tick or two, so the deck
                // area is checked with a tolerance; the player is released only after clearly leaving it.
                float clampedFwd = MathHelper.clamp(fwdPx, -46.5F, 44.5F);
                float clampedLat = MathHelper.clamp(latPx, -24.5F, 24.5F);
                float deckPx = getStandDeckHeightPx(getBoatLevel(boat), clampedFwd, clampedLat);
                double deckY = boat.getY() + SHIP_WATERLINE_OFFSET + deckPx / 16.0;
                remove = deckPx < 0.0F
                        || Math.abs(fwdPx - clampedFwd) > DECK_NET_TOLERANCE_PX
                        || Math.abs(latPx - clampedLat) > DECK_NET_TOLERANCE_PX
                        || player.getY() - deckY > 1.6 || player.getY() - deckY < -1.6;
            }
            if (remove) {
                it.remove();
                if (player != null) {
                    player.setNoGravity(false);
                    ServerPlayNetworking.send(player, new DeckStateS2CPayload(-1));
                }
            }
        }
    }

    /**
     * Ladder climbing: while the player stands next to the starboard ladder and holds jump or forward,
     * they are moved up along the ladder and finally placed on the main deck.
     */
    private static void tickClimbers(MinecraftServer server) {
        long now = server.getTicks();
        for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
            UUID uuid = player.getUuid();
            BoatInput input = INPUTS.get(uuid);
            boolean fresh = input != null && now - input.tick() <= 4;
            boolean hold = fresh && (input.jump() || input.forward());

            ClimbState climb = CLIMBERS.get(uuid);

            if (DECK_RIDERS.containsKey(uuid)) {
                CLIMBERS.remove(uuid);
                continue;
            }
            if (player.hasVehicle() || player.isSpectator() || !player.isAlive()
                    || !(player.getWorld() instanceof ServerWorld world)) {
                if (CLIMBERS.remove(uuid) != null) {
                    player.setNoGravity(false);
                }
                continue;
            }

            // Look for a level 4-5 ship whose starboard ladder zone the player is standing in.
            BoatEntity zoneBoat = null;
            Box searchBox = player.getBoundingBox().expand(5.0, 3.0, 5.0);
            for (BoatEntity boat : world.getEntitiesByClass(BoatEntity.class, searchBox,
                    b -> !(b instanceof ChestBoatEntity) && getBoatLevel(b) >= 4)) {
                double dx = player.getX() - boat.getX();
                double dz = player.getZ() - boat.getZ();
                double fwd = toShipForward(boat.getYaw(), dx, dz);
                double lat = toShipLateral(boat.getYaw(), dx, dz);
                double relY = player.getY() - boat.getY();
                if (Math.abs(fwd) <= SHIP_LADDER_ZONE_HALF_LEN
                        && lat >= SHIP_LADDER_ZONE_MIN_LAT && lat <= SHIP_LADDER_ZONE_MAX_LAT
                        && relY >= SHIP_LADDER_ZONE_MIN_Y && relY <= SHIP_LADDER_ZONE_MAX_Y) {
                    zoneBoat = boat;
                    break;
                }
            }

            if (climb != null) {
                if (zoneBoat == null || zoneBoat != climb.boat || !hold) {
                    CLIMBERS.remove(uuid);
                    player.setNoGravity(false);
                    continue;
                }
                double deckTop = SHIP_WATERLINE_OFFSET + SHIP_DECK_PX / 16.0;
                climb.yOffset = Math.min(climb.yOffset + SHIP_CLIMB_SPEED, deckTop);
                if (climb.yOffset >= deckTop - 1.0E-4) {
                    CLIMBERS.remove(uuid);
                    Vec3d off = shipToWorldOffset(climb.boat.getYaw(), 0.0, -1.15);
                    double x = climb.boat.getX() + off.x;
                    double z = climb.boat.getZ() + off.z;
                    double y = climb.boat.getY() + deckTop + 0.001;
                    player.setNoGravity(true);
                    player.setVelocity(Vec3d.ZERO);
                    player.fallDistance = 0.0F;
                    player.networkHandler.requestTeleport(x, y, z, player.getYaw(), player.getPitch());
                    DECK_RIDERS.put(uuid, climb.boat);
                    ServerPlayNetworking.send(player, new DeckStateS2CPayload(climb.boat.getId()));
                    world.playSound(null, climb.boat.getBlockPos(), SoundEvents.ENTITY_PLAYER_SPLASH, SoundCategory.PLAYERS, 0.6F, 1.4F);
                } else {
                    Vec3d off = shipToWorldOffset(climb.boat.getYaw(), 0.0, SHIP_LADDER_LAT);
                    double x = climb.boat.getX() + off.x;
                    double z = climb.boat.getZ() + off.z;
                    double y = climb.boat.getY() + climb.yOffset;
                    player.setVelocity(Vec3d.ZERO);
                    player.fallDistance = 0.0F;
                    player.networkHandler.requestTeleport(x, y, z, player.getYaw(), player.getPitch());
                }
            } else if (zoneBoat != null) {
                if (hold) {
                    double start = MathHelper.clamp(player.getY() - zoneBoat.getY(), SHIP_LADDER_ZONE_MIN_Y, SHIP_WATERLINE_OFFSET + 0.1);
                    CLIMBERS.put(uuid, new ClimbState(zoneBoat, start));
                    player.setVelocity(Vec3d.ZERO);
                    player.setNoGravity(true);
                    player.fallDistance = 0.0F;
                } else {
                    Long last = LAST_HINT_TICK.get(uuid);
                    if (last == null || now - last >= 25) {
                        LAST_HINT_TICK.put(uuid, now);
                        player.sendMessage(Text.translatable("message.furnaceboat.climb_hint").formatted(Formatting.YELLOW), true);
                    }
                }
            } else {
                LAST_HINT_TICK.remove(uuid);
            }
        }
    }

    /**
     * Cleans up server-side ship tracking when the boat is removed. Deck riders are cleared by
     * {@link #tickDeckRiders} and climbers by {@link #tickClimbers} on the next tick (both also
     * restore the gravity of their players and notify the client).
     */
    public static void onShipRemoved(BoatEntity boat) {
        ACTIVE_SHIPS.remove(boat);
    }

    // ------------------------------------------------------------------
    // Upgrade requirements
    // ------------------------------------------------------------------

    /**
     * One material needed for the next upgrade: matcher counts items in the inventory.
     * {@code nameKey} is an optional custom translation key for the material name (e.g. for "any banner").
     */
    public record UpgradeRequirement(Predicate<ItemStack> matcher, Item displayItem, int count,
                                     @Nullable String nameKey) {
        public boolean matches(ItemStack stack) {
            return !stack.isEmpty() && this.matcher.test(stack);
        }

        public Text getName() {
            return this.nameKey != null ? Text.translatable(this.nameKey) : this.displayItem.getName();
        }
    }

    public static Item getPlanksItem(BoatEntity.Type type) {
        return switch (type) {
            case OAK -> Items.OAK_PLANKS;
            case SPRUCE -> Items.SPRUCE_PLANKS;
            case BIRCH -> Items.BIRCH_PLANKS;
            case JUNGLE -> Items.JUNGLE_PLANKS;
            case ACACIA -> Items.ACACIA_PLANKS;
            case CHERRY -> Items.CHERRY_PLANKS;
            case DARK_OAK -> Items.DARK_OAK_PLANKS;
            case MANGROVE -> Items.MANGROVE_PLANKS;
            case BAMBOO -> Items.BAMBOO_PLANKS;
        };
    }

    public static Item getFenceItem(BoatEntity.Type type) {
        return switch (type) {
            case OAK -> Items.OAK_FENCE;
            case SPRUCE -> Items.SPRUCE_FENCE;
            case BIRCH -> Items.BIRCH_FENCE;
            case JUNGLE -> Items.JUNGLE_FENCE;
            case ACACIA -> Items.ACACIA_FENCE;
            case CHERRY -> Items.CHERRY_FENCE;
            case DARK_OAK -> Items.DARK_OAK_FENCE;
            case MANGROVE -> Items.MANGROVE_FENCE;
            case BAMBOO -> Items.BAMBOO_FENCE;
        };
    }

    /**
     * Materials needed to upgrade from {@code currentLevel} to the next level for a boat of the given wood type.
     * Empty list on max level.
     */
    public static List<UpgradeRequirement> getUpgradeRequirements(int currentLevel, BoatEntity.Type type) {
        return switch (currentLevel) {
            case 1 -> List.of(new UpgradeRequirement(stack -> stack.isOf(Items.STONE), Items.STONE, UPGRADE_COST, null));
            case 2 -> List.of(new UpgradeRequirement(stack -> stack.isOf(Items.COPPER_INGOT), Items.COPPER_INGOT, UPGRADE_COST, null));
            case 3 -> {
                Item planks = getPlanksItem(type);
                Item fence = getFenceItem(type);
                List<UpgradeRequirement> list = new ArrayList<>();
                list.add(new UpgradeRequirement(stack -> stack.isOf(Items.IRON_INGOT), Items.IRON_INGOT, UPGRADE_COST, null));
                list.add(new UpgradeRequirement(stack -> stack.isOf(planks), planks, 32, null));
                list.add(new UpgradeRequirement(stack -> stack.isOf(fence), fence, 7, null));
                list.add(new UpgradeRequirement(stack -> stack.isOf(Items.LADDER), Items.LADDER, 2, null));
                yield List.copyOf(list);
            }
            case 4 -> List.of(new UpgradeRequirement(stack -> stack.getItem() instanceof BannerItem, Items.WHITE_BANNER, 2,
                    "item.furnaceboat.any_banner"));
            default -> List.of();
        };
    }

    public static int countMatching(PlayerEntity player, UpgradeRequirement requirement) {
        int count = 0;
        net.minecraft.entity.player.PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < inventory.size(); i++) {
            ItemStack stack = inventory.getStack(i);
            if (requirement.matches(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    public static void removeMatching(PlayerEntity player, UpgradeRequirement requirement, int amount) {
        net.minecraft.entity.player.PlayerInventory inventory = player.getInventory();
        int left = amount;
        for (int i = 0; i < inventory.size() && left > 0; i++) {
            ItemStack stack = inventory.getStack(i);
            if (requirement.matches(stack)) {
                int take = Math.min(left, stack.getCount());
                stack.decrement(take);
                left -= take;
            }
        }
        inventory.markDirty();
    }

    // ------------------------------------------------------------------
    // Part installation order and upgrade level (stored in command tags)
    // ------------------------------------------------------------------

    public static String installTagForPart(String part) {
        return switch (part) {
            case PART_TABLE -> TABLE_TAG;
            case PART_FURNACE -> FURNACE_TAG;
            case PART_CHEST -> CHEST_TAG;
            case PART_BED -> BED_TAG;
            default -> "";
        };
    }

    private static String positionTag(int position, String part) {
        return POSITION_TAG_PREFIX + position + "_" + part;
    }

    private static int getPartPositionRaw(BoatEntity boat, String part) {
        for (int position = 1; position <= MAX_LEVEL; position++) {
            if (boat.getCommandTags().contains(positionTag(position, part))) {
                return position;
            }
        }
        return 0;
    }

    private static boolean isPositionTaken(BoatEntity boat, int position) {
        String prefix = POSITION_TAG_PREFIX + position + "_";
        for (String part : PARTS) {
            if (boat.getCommandTags().contains(prefix + part)) {
                return true;
            }
        }
        return false;
    }

    private static int nextFreePosition(BoatEntity boat) {
        for (int position = 1; position <= MAX_LEVEL; position++) {
            if (!isPositionTaken(boat, position)) {
                return position;
            }
        }
        return 0;
    }

    /**
     * Repairs order tags: drops positions of parts that are not installed and assigns
     * positions to parts from older saves that were installed before order tracking existed.
     */
    public static void ensurePartPositions(BoatEntity boat) {
        // Remove order tags of parts that are not installed and duplicate leftovers
        java.util.Set<String> validTags = new java.util.HashSet<>();
        for (String part : PARTS) {
            if (boat.getCommandTags().contains(installTagForPart(part))) {
                int position = getPartPositionRaw(boat, part);
                if (position > 0) {
                    validTags.add(positionTag(position, part));
                }
            }
        }
        List<String> snapshot = new ArrayList<>(boat.getCommandTags());
        for (String tag : snapshot) {
            if (tag.startsWith(POSITION_TAG_PREFIX) && !validTags.contains(tag)) {
                boat.removeCommandTag(tag);
            }
        }

        // Compatibility: boats from before the upgrade system have no order tags yet
        for (String part : LEGACY_ORDER) {
            if (boat.getCommandTags().contains(installTagForPart(part)) && getPartPositionRaw(boat, part) == 0) {
                int position = nextFreePosition(boat);
                if (position > 0) {
                    boat.addCommandTag(positionTag(position, part));
                }
            }
        }
    }

    /**
     * @return 1..MAX_LEVEL — installation position of the part on the boat, or 0 if the part is not installed
     */
    public static int getPartPosition(BoatEntity boat, String part) {
        ensurePartPositions(boat);
        return getPartPositionRaw(boat, part);
    }

    public static void assignPartPosition(BoatEntity boat, String part) {
        ensurePartPositions(boat);
        if (getPartPositionRaw(boat, part) > 0) {
            return;
        }
        int position = nextFreePosition(boat);
        if (position > 0) {
            boat.addCommandTag(positionTag(position, part));
        }
    }

    public static int getBoatLevel(BoatEntity boat) {
        for (int level = MAX_LEVEL; level >= MIN_LEVEL; level--) {
            if (boat.getCommandTags().contains(LEVEL_TAG_PREFIX + level)) {
                return level;
            }
        }
        return MIN_LEVEL;
    }

    public static void setBoatLevel(BoatEntity boat, int level) {
        int clamped = Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
        for (int l = MIN_LEVEL; l <= MAX_LEVEL; l++) {
            if (l != clamped) {
                boat.removeCommandTag(LEVEL_TAG_PREFIX + l);
            }
        }
        boat.addCommandTag(LEVEL_TAG_PREFIX + clamped);
        // The level 4/5 frigate is bigger along its length; refresh the oriented hitbox
        boat.calculateDimensions();
    }

    public static boolean isUpgraded(BoatEntity boat) {
        return getBoatLevel(boat) >= 2;
    }

    // ------------------------------------------------------------------
    // Upgraded boat item (carries its level via ENTITY_DATA, restored when placed)
    // ------------------------------------------------------------------

    public static Item getBoatItem(BoatEntity boat) {
        return switch (boat.getVariant()) {
            case OAK -> Items.OAK_BOAT;
            case SPRUCE -> Items.SPRUCE_BOAT;
            case BIRCH -> Items.BIRCH_BOAT;
            case JUNGLE -> Items.JUNGLE_BOAT;
            case ACACIA -> Items.ACACIA_BOAT;
            case CHERRY -> Items.CHERRY_BOAT;
            case DARK_OAK -> Items.DARK_OAK_BOAT;
            case MANGROVE -> Items.MANGROVE_BOAT;
            case BAMBOO -> Items.BAMBOO_RAFT;
        };
    }

    /** Item stack of an upgraded boat: level is stored in the entity data and applied when placed. */
    public static ItemStack createUpgradedBoatStack(Item baseItem, int level) {
        int clamped = Math.max(1, Math.min(MAX_LEVEL, level));
        ItemStack stack = new ItemStack(baseItem);
        if (clamped <= 1) {
            return stack;
        }
        NbtCompound nbt = new NbtCompound();
        // `id` is required for ENTITY_DATA to be serialised safely in item stacks (1.21.1).
        nbt.putString("id", "minecraft:boat");
        NbtList tags = new NbtList();
        tags.add(NbtString.of(LEVEL_TAG_PREFIX + clamped));
        nbt.put("Tags", tags);
        stack.set(DataComponentTypes.ENTITY_DATA, NbtComponent.of(nbt));
        stack.set(DataComponentTypes.CUSTOM_NAME,
                Text.translatable("item.furnaceboat.upgraded_boat", clamped)
                        .setStyle(Style.EMPTY.withColor(Formatting.GOLD).withItalic(false)));
        stack.set(DataComponentTypes.LORE, new LoreComponent(List.of(
                Text.translatable("tooltip.furnaceboat.boat_level", clamped).setStyle(Style.EMPTY.withColor(Formatting.GRAY))
        )));
        stack.set(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return stack;
    }

    public static ItemStack createUpgradedBoatStack(BoatEntity boat) {
        return createUpgradedBoatStack(getBoatItem(boat), getBoatLevel(boat));
    }

    // ------------------------------------------------------------------
    // Synced state (level + part positions), size and seats
    // ------------------------------------------------------------------

    /**
     * Packs the boat state into one int: bits 0..2 = level, then 3 bits per part
     * (table, furnace, chest, bed) holding the installation position 0..5.
     */
    public static int packBoatState(BoatEntity boat) {
        ensurePartPositions(boat);
        int state = getBoatLevel(boat) & 7;
        for (int i = 0; i < PARTS.length; i++) {
            state |= (getPartPositionRaw(boat, PARTS[i]) & 7) << (3 + i * 3);
        }
        return state;
    }

    public static int stateLevel(int state) {
        int level = state & 7;
        return level >= MIN_LEVEL && level <= MAX_LEVEL ? level : MIN_LEVEL;
    }

    public static int statePartPosition(int state, int partIndex) {
        return (state >> (3 + partIndex * 3)) & 7;
    }

    public static boolean stateHasPart(int state, int partIndex) {
        return statePartPosition(state, partIndex) > 0;
    }

    public static int stateInstalledCount(int state) {
        int count = 0;
        for (int i = 0; i < PARTS.length; i++) {
            if (stateHasPart(state, i)) {
                count++;
            }
        }
        return count;
    }

    /**
     * A part is active (usable and visible) when its installation position fits into the boat level.
     */
    public static boolean isPartActive(int state, int partIndex) {
        int position = statePartPosition(state, partIndex);
        return position > 0 && position <= stateLevel(state);
    }

    public static int countActiveParts(int state) {
        int count = 0;
        for (int i = 0; i < PARTS.length; i++) {
            if (isPartActive(state, i)) {
                count++;
            }
        }
        return count;
    }

    /** State of the boat on the current side (server NBT tags or synced client copy). */
    public static int resolveState(BoatEntity boat) {
        World world = boat.getWorld();
        if (world != null && world.isClient && clientStateProvider != null) {
            return clientStateProvider.applyAsInt(boat);
        }
        return packBoatState(boat);
    }

    public static void setClientStateProvider(ToIntFunction<BoatEntity> provider) {
        clientStateProvider = provider;
    }

    /** Horizontal (length/width) scale relative to the vanilla boat, used for the level-1 model and shadow. */
    public static float getBoatScale(int level) {
        int clamped = Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
        return LEVEL_WIDTHS[clamped] / BASE_BOAT_WIDTH;
    }

    /** Vertical scale relative to the vanilla boat (levels 1-3; level 4/5 use a dedicated model). */
    public static float getBoatHeightScale(int level) {
        int clamped = Math.max(MIN_LEVEL, Math.min(MAX_LEVEL, level));
        return LEVEL_HEIGHTS[clamped] / BASE_BOAT_HEIGHT;
    }

    /**
     * Hitbox of the boat for its level: 1.375×0.5625 at level 1 (vanilla), about 2×0.62 blocks at
     * levels 2-3 and 3.25×2 blocks at levels 4-5 (the ~6.5 long oriented footprint is applied by the
     * oriented bounding box).
     */
    public static EntityDimensions getBoatDimensions(BoatEntity boat) {
        int level = stateLevel(resolveState(boat));
        float width = LEVEL_WIDTHS[level];
        float height = LEVEL_HEIGHTS[level];
        return EntityDimensions.changing(width, height).withEyeHeight(height);
    }

    /**
     * Interaction hitbox of a level 4-5 ship, fitted to the frigate model: about 3.25 blocks wide,
     * 6.44 blocks long (oriented by yaw) and 2 blocks tall. Returns {@code null} for all other boats
     * (they use the plain {@link #getBoatDimensions}). The physical height of the entity stays small
     * so the ship floats with a stable waterline.
     * <p>
     * Vanilla block collision only understands axis-aligned boxes, so the rotated rectangle would
     * normally be enclosed by its bounding box, which grows from 3.25x6.5 to ~7x7 at 45 degrees.
     * Instead the support of an ellipse with the same half axes is used:
     * {@code hx = sqrt((a*sin)^2 + (b*cos)^2)}. It matches the hull exactly along the axes and adds
     * only ~25% area at 45 degrees instead of ~125%, so the ship stops snagging on banks it is not
     * visibly touching.
     */
    @Nullable
    public static Box getOrientedShipBox(BoatEntity boat) {
        if (stateLevel(resolveState(boat)) < 4) {
            return null;
        }
        double yaw = Math.toRadians(boat.getYaw());
        double sin = Math.abs(Math.sin(yaw));
        double cos = Math.abs(Math.cos(yaw));
        double a = SHIP_BOX_HALF_LEN;
        double b = SHIP_BOX_HALF_WIDTH;
        double hx = Math.sqrt(a * a * sin * sin + b * b * cos * cos);
        double hz = Math.sqrt(a * a * cos * cos + b * b * sin * sin);
        // Shift the box along the centre line to match the slightly bow-heavy model.
        double x = boat.getX() - Math.sin(yaw) * SHIP_BOX_CENTER_FWD;
        double y = boat.getY();
        double z = boat.getZ() + Math.cos(yaw) * SHIP_BOX_CENTER_FWD;
        return new Box(x - hx, y, z - hz, x + hx, y + SHIP_BOX_HEIGHT, z + hz);
    }

    /**
     * How many entities (driver included) can be on board:
     * level 1 — 2 without parts, 1 if any part is usable/installed;
     * level 2 — 2, but only 1 with a bed;
     * level 3 — 2 even with a bed (the passenger sits on the bed);
     * levels 4-5 — 5 (driver at the helm + 4 passengers along the centre line).
     */
    public static int getSeatCount(BoatEntity boat) {
        int state = resolveState(boat);
        int level = stateLevel(state);
        if (level == 1) {
            return countActiveParts(state) > 0 ? 1 : 2;
        }
        if (level == 2) {
            return isPartActive(state, PART_INDEX_BED) ? 1 : 2;
        }
        if (level == 3) {
            return 2;
        }
        return 5;
    }

    /**
     * Seat position of a passenger relative to the boat position (in blocks, already rotated by the boat yaw).
     * The first passenger is always the driver (the only one who can row).
     */
    public static Vec3d getPassengerSeatPosition(BoatEntity boat, Entity passenger, EntityDimensions dimensions) {
        int state = resolveState(boat);
        int level = stateLevel(state);
        List<Entity> passengers = boat.getPassengerList();
        int index = passengers.indexOf(passenger);
        if (index < 0) {
            index = 0;
        }
        float yawRotation = -boat.getYaw() * (float) (Math.PI / 180.0);

        if (level >= 4) {
            int seat = Math.max(0, Math.min(SHIP_SEAT_FWD_PX.length - 1, index));
            return new Vec3d(0.0, SHIP_WATERLINE_OFFSET + SHIP_SEAT_Y_PX[seat] / 16.0,
                    SHIP_SEAT_FWD_PX[seat] / 16.0).rotateY(yawRotation);
        }

        boolean bedActive = isPartActive(state, PART_INDEX_BED);

        if (level >= 2) {
            float yPx = LEVEL_DECK_PX[level];
            float fwdPx;
            if (level == 2) {
                // Level 2 has a single seat (in front of the bed) when a bed is installed
                fwdPx = bedActive ? 6.0F : (index <= 0 ? 8.0F : -10.0F);
            } else {
                if (index <= 0) {
                    fwdPx = 8.0F;
                } else if (bedActive) {
                    // The rear passenger sits on the bed
                    fwdPx = -6.5F;
                    yPx += BED_HEIGHT;
                } else {
                    fwdPx = -10.0F;
                }
            }
            return new Vec3d(0.0, SHIP_WATERLINE_OFFSET + yPx / 16.0, fwdPx / 16.0).rotateY(yawRotation);
        }

        // Level 1: vanilla layout
        float forward;
        boolean rear = false;
        if (passengers.size() > 1) {
            if (index <= 0) {
                forward = 0.2F;
            } else {
                forward = -0.6F;
                rear = true;
            }
            if (passenger instanceof net.minecraft.entity.passive.AnimalEntity) {
                forward += 0.2F;
            }
        } else if (countActiveParts(state) > 0) {
            forward = -0.6F;
            rear = true;
        } else {
            forward = 0.0F;
        }

        double y = boat.getVariant() == BoatEntity.Type.BAMBOO
                ? (double) (dimensions.height() * 0.8888889F)
                : (double) (dimensions.height() / 3.0F);
        if (rear && bedActive) {
            y += (double) (BED_HEIGHT / 16.0F);
        }
        return new Vec3d(0.0, y, (double) forward).rotateY(yawRotation);
    }

    // ------------------------------------------------------------------
    // Ship geometry helpers (shared by renderer, dismount and client deck logic)
    // ------------------------------------------------------------------

    /** Converts a world-space offset from the boat centre to ship-local (forward, lateral) in blocks. */
    public static double toShipForward(float yawDeg, double dx, double dz) {
        double r = Math.toRadians(yawDeg);
        return -dx * Math.sin(r) + dz * Math.cos(r);
    }

    public static double toShipLateral(float yawDeg, double dx, double dz) {
        double r = Math.toRadians(yawDeg);
        return dx * Math.cos(r) + dz * Math.sin(r);
    }

    /** Converts ship-local (forward, lateral) in blocks to a world-space offset (y = 0). */
    public static Vec3d shipToWorldOffset(float yawDeg, double fwd, double lat) {
        double r = Math.toRadians(yawDeg);
        double c = Math.cos(r);
        double s = Math.sin(r);
        return new Vec3d(lat * c - fwd * s, 0.0, lat * s + fwd * c);
    }

    /**
     * @return deck height in pixels above the waterline for the given local position on a level 4/5 ship,
     * or -1 if the position is not on the deck.
     */
    public static float getShipDeckHeightPx(int level, float fwd, float lat) {
        if (level < 4) {
            return -1.0F;
        }
        if (fwd >= SHIP_QUARTER_DECK_MIN_X && fwd <= SHIP_QUARTER_DECK_MAX_X
                && Math.abs(lat) <= SHIP_QUARTER_DECK_HALF_Z) {
            return SHIP_QUARTERDECK_PX;
        }
        if (fwd >= SHIP_MAIN_DECK_MIN_X && fwd <= SHIP_MAIN_DECK_MAX_X
                && Math.abs(lat) <= SHIP_MAIN_DECK_HALF_Z) {
            return SHIP_DECK_PX;
        }
        return -1.0F;
    }

    /** World-space position of a seat on the boat (relative to the boat origin, y = deck height). */
    public static Vec3d getShipSeatOffset(BoatEntity boat, int index) {
        int seat = Math.max(0, Math.min(SHIP_SEAT_FWD_PX.length - 1, index));
        Vec3d off = shipToWorldOffset(boat.getYaw(), SHIP_SEAT_FWD_PX[seat] / 16.0, 0.0);
        return new Vec3d(off.x, SHIP_WATERLINE_OFFSET + SHIP_SEAT_Y_PX[seat] / 16.0, off.z);
    }

    /**
     * @return deck height in pixels above the waterline where a player can stand on a level 4-5 ship,
     * or -1 if the local position (pixels, +fwd = bow, +lat = port) is off the deck.
     * The walkable area is kept slightly inside the bulwarks.
     */
    public static float getStandDeckHeightPx(int level, float fwdPx, float latPx) {
        if (level < 4) {
            return -1.0F;
        }
        if (Math.abs(latPx) > 24.5F) {
            return -1.0F;
        }
        if (fwdPx >= -46.5F && fwdPx <= -37.0F) {
            return SHIP_QUARTERDECK_PX;
        }
        if (fwdPx > -37.0F && fwdPx <= 44.5F) {
            return SHIP_DECK_PX;
        }
        return -1.0F;
    }

    /**
     * Water height scan for level 4-5 ships (a copy of the vanilla BoatEntity#getWaterHeightBelow logic
     * that uses the small physics height instead of the tall 2-block interaction hitbox).
     */
    public static float getShipWaterHeightBelow(BoatEntity boat, float fallVelocity) {
        Box box = boat.getBoundingBox();
        int minX = MathHelper.floor(box.minX);
        int maxX = MathHelper.ceil(box.maxX);
        int minZ = MathHelper.floor(box.minZ);
        int maxZ = MathHelper.ceil(box.maxZ);
        double top = boat.getY() + BASE_BOAT_HEIGHT;
        int topFloor = MathHelper.floor(top);
        int topCeil = MathHelper.ceil(top - fallVelocity);
        BlockPos.Mutable mutable = new BlockPos.Mutable();
        outer:
        for (int y = topFloor; y < topCeil; y++) {
            float f = 0.0F;
            for (int x = minX; x < maxX; x++) {
                for (int z = minZ; z < maxZ; z++) {
                    mutable.set(x, y, z);
                    FluidState fluidState = boat.getWorld().getFluidState(mutable);
                    if (fluidState.isIn(FluidTags.WATER)) {
                        f = Math.max(f, fluidState.getHeight(boat.getWorld(), mutable));
                    }
                    if (f >= 1.0F) {
                        continue outer;
                    }
                }
            }
            if (f < 1.0F) {
                return (float) y + f;
            }
        }
        return (float) (topCeil + 1);
    }

    /**
     * Drops all installed parts (and the chest contents) when the boat is destroyed.
     * An upgraded boat (level 2+) also drops itself as an upgraded boat item.
     * Called from {@code BoatEntity.remove} before the entity is actually removed.
     *
     * @return true if the removal was handled as a destruction (so the caller must not handle it again)
     */
    public static boolean dropInstalledParts(BoatEntity boat, Entity.RemovalReason reason) {
        if (boat instanceof ChestBoatEntity || reason != Entity.RemovalReason.KILLED) {
            return false;
        }
        if (!(boat.getWorld() instanceof ServerWorld world)) {
            return false;
        }
        onShipRemoved(boat);
        if (!world.getGameRules().getBoolean(GameRules.DO_ENTITY_DROPS)) {
            return true;
        }
        ensurePartPositions(boat);
        int level = getBoatLevel(boat);
        if (level >= 2) {
            boat.dropStack(createUpgradedBoatStack(boat), 0.3F);
        }
        if (boat.getCommandTags().contains(TABLE_TAG)) {
            boat.dropStack(new ItemStack(Items.CRAFTING_TABLE), 0.3F);
        }
        if (boat.getCommandTags().contains(FURNACE_TAG)) {
            boat.dropStack(new ItemStack(Items.FURNACE), 0.3F);
        }
        if (boat.getCommandTags().contains(CHEST_TAG)) {
            DefaultedList<ItemStack> stacks = ((AttachmentTarget) boat).getAttached(CHEST_INVENTORY);
            if (stacks != null) {
                for (int i = 0; i < stacks.size(); i++) {
                    ItemStack stack = stacks.get(i);
                    if (!stack.isEmpty()) {
                        boat.dropStack(stack.copy(), 0.3F);
                        stacks.set(i, ItemStack.EMPTY);
                    }
                }
            }
            boat.dropStack(new ItemStack(Items.CHEST), 0.3F);
        }
        if (boat.getCommandTags().contains(BED_TAG)) {
            boat.dropStack(new ItemStack(getInstalledBedItem(boat)), 0.3F);
        }
        return true;
    }

    /** The bed item installed on the boat (kept in a command tag so the colour drops correctly). */
    public static Item getInstalledBedItem(BoatEntity boat) {
        for (String tag : boat.getCommandTags()) {
            if (tag.startsWith(BED_ITEM_TAG_PREFIX)) {
                Identifier id = Identifier.tryParse(tag.substring(BED_ITEM_TAG_PREFIX.length()));
                if (id != null) {
                    Item item = Registries.ITEM.get(id);
                    if (item instanceof BedItem) {
                        return item;
                    }
                }
            }
        }
        return Items.RED_BED;
    }

    /**
     * Dismounts extra passengers if the boat lost a seat (e.g. a part was installed on a level 1 boat
     * or a bed was installed on a level 2 boat).
     */
    public static void enforceSeatLimit(BoatEntity boat) {
        World world = boat.getWorld();
        if (world == null || world.isClient) {
            return;
        }
        List<Entity> passengers = new ArrayList<>(boat.getPassengerList());
        int seats = getSeatCount(boat);
        for (int i = seats; i < passengers.size(); i++) {
            passengers.get(i).stopRiding();
        }
    }

    // ------------------------------------------------------------------
    // Server tick: chimney smoke for the level 4/5 frigate
    // ------------------------------------------------------------------

    public static void serverTickShip(BoatEntity boat) {
        if (boat instanceof ChestBoatEntity) {
            return;
        }
        if (!(boat.getWorld() instanceof ServerWorld serverWorld)) {
            return;
        }
        if (getBoatLevel(boat) < 4) {
            return;
        }
        int until = ((AttachmentTarget) boat).getAttachedOrElse(SMOKE_UNTIL, 0);
        if (until > serverWorld.getTime()) {
            if (boat.age % 2 == 0) {
                Vec3d off = shipToWorldOffset(boat.getYaw(), SHIP_CHIMNEY_FWD_PX / 16.0, SHIP_CHIMNEY_LAT_PX / 16.0);
                serverWorld.spawnParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        boat.getX() + off.x, boat.getY() + SHIP_WATERLINE_OFFSET + SHIP_CHIMNEY_TOP_PX / 16.0,
                        boat.getZ() + off.z, 1, 0.04, 0.01, 0.04, 0.01);
            }
        } else {
            ACTIVE_SHIPS.remove(boat);
        }
    }

    /** Keeps the chimney smoking for a short while (called from the workshop while the furnace burns). */
    public static void puffSmoke(BoatEntity boat, int worldTime) {
        ((AttachmentTarget) boat).setAttached(SMOKE_UNTIL, worldTime + 12);
        ACTIVE_SHIPS.add(boat);
    }

    // ------------------------------------------------------------------
    // Client sync
    // ------------------------------------------------------------------

    public static void syncBoatState(BoatEntity boat) {
        if (!(boat.getWorld() instanceof ServerWorld serverWorld)) {
            return;
        }
        BoatStateS2CPayload payload = new BoatStateS2CPayload(boat.getId(), packBoatState(boat));
        double rangeSq = 128.0 * 128.0;
        for (ServerPlayerEntity player : serverWorld.getPlayers()) {
            if (player.squaredDistanceTo(boat) <= rangeSq) {
                ServerPlayNetworking.send(player, payload);
            }
        }
    }

    // ------------------------------------------------------------------
    // Interaction
    // ------------------------------------------------------------------

    private static ActionResult onUseEntity(PlayerEntity player, World world, Hand hand, Entity entity,
                                           @Nullable EntityHitResult hitResult) {
        // Лодка с сундуком (ChestBoatEntity) остаётся ванильной: у неё уже есть свой сундук.
        if (hand != Hand.MAIN_HAND || !(entity instanceof BoatEntity boat)
                || boat instanceof ChestBoatEntity || player.isSpectator()) {
            return ActionResult.PASS;
        }

        ItemStack stack = player.getStackInHand(hand);
        boolean hasFurnace = boat.getCommandTags().contains(FURNACE_TAG);
        boolean hasTable = boat.getCommandTags().contains(TABLE_TAG);
        boolean hasBed = boat.getCommandTags().contains(BED_TAG);
        boolean hasChest = boat.getCommandTags().contains(CHEST_TAG);

        boolean installFurnace = !hasFurnace && stack.isOf(Items.FURNACE);
        boolean installTable = !hasTable && stack.isOf(Items.CRAFTING_TABLE);
        boolean installBed = !hasBed && stack.getItem() instanceof BedItem;
        boolean installChest = !hasChest && stack.isOf(Items.CHEST);
        boolean installAnything = installFurnace || installTable || installBed || installChest;
        boolean openWorkshop = player.isSneaking() && (hasFurnace || hasTable || hasBed || hasChest)
                && !installAnything;

        if (!installAnything && !openWorkshop) {
            // Level 4-5 ships: you have to climb aboard using the ladder and stand on the deck before sitting.
            if (!world.isClient && stateLevel(resolveState(boat)) >= 4 && !isDeckRider(player, boat)) {
                player.sendMessage(Text.translatable("message.furnaceboat.board_needs_deck").formatted(Formatting.YELLOW), true);
                return ActionResult.SUCCESS;
            }
            return ActionResult.PASS;
        }

        // Решение принимает только сервер: клиент просто отправляет пакет взаимодействия.
        if (world.isClient) {
            return ActionResult.PASS;
        }

        if (installAnything) {
            // Кровать не помещается в обычную лодку 1 уровня
            if (installBed && getBoatLevel(boat) < BED_MIN_LEVEL) {
                player.sendMessage(Text.translatable("message.furnaceboat.bed_needs_level")
                        .formatted(Formatting.RED), true);
                return ActionResult.SUCCESS;
            }

            String part;
            String partKey;
            if (installFurnace) {
                part = PART_FURNACE;
                boat.addCommandTag(FURNACE_TAG);
                partKey = "message.furnaceboat.part_furnace";
            } else if (installTable) {
                part = PART_TABLE;
                boat.addCommandTag(TABLE_TAG);
                partKey = "message.furnaceboat.part_table";
            } else if (installBed) {
                part = PART_BED;
                boat.addCommandTag(BED_TAG);
                boat.addCommandTag(BED_ITEM_TAG_PREFIX + Registries.ITEM.getId(stack.getItem()));
                partKey = "message.furnaceboat.part_bed";
            } else {
                part = PART_CHEST;
                boat.addCommandTag(CHEST_TAG);
                partKey = "message.furnaceboat.part_chest";
            }
            assignPartPosition(boat, part);

            if (!player.isCreative()) {
                stack.decrement(1);
            }

            // Места зависят от установленных деталей: лишние пассажиры высаживаются
            enforceSeatLimit(boat);
            syncBoatState(boat);

            world.playSound(null, boat.getBlockPos(), SoundEvents.BLOCK_WOOD_PLACE,
                    SoundCategory.BLOCKS, 1.0F, 1.3F);
            player.sendMessage(Text.translatable("message.furnaceboat.installed", Text.translatable(partKey)), true);
            int position = getPartPosition(boat, part);
            int level = getBoatLevel(boat);
            if (position > level) {
                player.sendMessage(Text.translatable("message.furnaceboat.part_locked_hint", position, level)
                        .formatted(Formatting.YELLOW), false);
            }
            player.sendMessage(Text.translatable("message.furnaceboat.installed_hint").formatted(Formatting.GRAY), false);
            return ActionResult.SUCCESS;
        }

        player.openHandledScreen(new SimpleNamedScreenHandlerFactory(
                (syncId, inventory, p) -> new BoatWorkshopScreenHandler(syncId, inventory, boat),
                Text.translatable("gui.furnaceboat.title")
        ));
        return ActionResult.SUCCESS;
    }

    /** Rounds a level into the valid range. */
    public static int clampLevel(int level) {
        return MathHelper.clamp(level, MIN_LEVEL, MAX_LEVEL);
    }
}
