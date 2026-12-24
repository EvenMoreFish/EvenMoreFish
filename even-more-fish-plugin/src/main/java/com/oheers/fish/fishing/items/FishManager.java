package com.oheers.fish.fishing.items;

import com.oheers.fish.EvenMoreFish;
import com.oheers.fish.FishUtils;
import com.oheers.fish.api.Logging;
import com.oheers.fish.api.boost.RarityBoostRegistry;
import com.oheers.fish.api.fishing.items.AbstractFishManager;
import com.oheers.fish.api.fishing.items.IFish;
import com.oheers.fish.api.fishing.items.IRarity;
import com.oheers.fish.api.fishing.items.RarityKey;
import com.oheers.fish.api.registry.EMFRegistry;
import com.oheers.fish.api.requirement.RequirementContext;
import com.oheers.fish.competition.Competition;
import com.oheers.fish.competition.CompetitionManager;
import com.oheers.fish.config.MainConfig;
import com.oheers.fish.database.DatabaseUtil;
import com.oheers.fish.database.data.FishRarityKey;
import com.oheers.fish.database.data.UserFishRarityKey;
import com.oheers.fish.database.model.fish.FishStats;
import com.oheers.fish.database.model.user.UserFishStats;
import com.oheers.fish.exceptions.InvalidFishException;
import com.oheers.fish.fishing.Processor;
import com.oheers.fish.fishing.items.config.FishConversions;
import com.oheers.fish.fishing.items.config.RarityConversions;
import com.oheers.fish.fishing.rods.CustomRod;
import com.oheers.fish.items.nbt.NbtKeys;
import com.oheers.fish.items.nbt.abstracted.NBTHolder;
import com.oheers.fish.plugin.PluginDataManager;
import com.oheers.fish.utils.WeightedRandom;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Skull;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;

public class FishManager extends AbstractFishManager<IRarity> {

    private static FishManager instance;

    private FishManager() {
        super();
    }

    public static @NonNull FishManager getInstance() {
        if (instance == null) {
            instance = new FishManager();
        }
        return instance;
    }

    @Override
    protected void performPreLoadConversions() {
        new RarityConversions().performCheck();
        new FishConversions().performCheck();
    }

    @Override
    protected void loadItems() {
        loadItemsFromFiles(
                "rarities",
                this::loadRaritySafely,
                Rarity::getId,
                rarity -> shouldSkipRarity(rarity, getItemMap())
        );
    }

    @Override
    protected void logLoadedItems() {
        int totalFish = getItemMap().values().stream()
                .mapToInt(rarity -> rarity.getOriginalFishList().size())
                .sum();

        EvenMoreFish.getInstance().getLogger().info(() ->
                "Loaded FishManager with %d Rarities and %d Fish."
                        .formatted(getItemMap().size(), totalFish)
        );
    }

    /* Original Fish Manager Functionality Below */

    @Override
    public @Nullable IRarity getRarity(@NonNull String rarityName) {
        return getItem(rarityName);
    }

    @Override
    public @Nullable IFish getFish(@NonNull String rarityName, @NonNull String fishName) {
        final IRarity rarity = getRarity(rarityName);
        return rarity != null ? rarity.getFish(fishName) : null;
    }

    @Override
    public @Nullable IFish getFish(@Nullable ItemStack item) {
        if (item == null || item.isEmpty()) {
            return null;
        }
        NBTHolder<ItemStack> holder = NBTHolder.itemStack(item);
        String nameString = holder.getString(NbtKeys.EMF_FISH_NAME.get());
        String playerString = holder.getString(NbtKeys.EMF_FISH_PLAYER.get());
        String rarityString = holder.getString(NbtKeys.EMF_FISH_RARITY.get());
        Float length = holder.getFloat(NbtKeys.EMF_FISH_LENGTH.get());
        Integer randomIndex = holder.getInteger(NbtKeys.EMF_FISH_RANDOM_INDEX.get());

        if (nameString == null) {
            Logging.debug("ItemStack does not have a fish name set. It is not a fish.");
            return null;
        }
        if (rarityString == null) {
            Logging.debug("ItemStack does not have a rarity set. It is not a fish.");
            return null;
        }

        RarityKey key = RarityKey.of(rarityString, nameString);
        if (key == null) {
            return null;
        }

        IFish fish = key.getFish();
        if (randomIndex != null) {
            fish.getFactory().setRandomIndex(randomIndex);
        }
        fish.setLength(length);
        if (playerString != null) {
            try {
                fish.setFisherman(UUID.fromString(playerString));
            } catch (IllegalArgumentException exception) {
                fish.setFisherman((OfflinePlayer) null);
            }
        }
        return fish;
    }

    @Override
    public @Nullable IFish getFish(@Nullable Skull skull, @Nullable Player fisher) {
        if (skull == null) {
            return null;
        }
        PersistentDataContainer pdc = skull.getPersistentDataContainer();

        final String nameString = pdc.get(NbtKeys.EMF_FISH_NAME.get(), PersistentDataType.STRING);
        final String playerString = pdc.get(NbtKeys.EMF_FISH_PLAYER.get(), PersistentDataType.STRING);
        final String rarityString = pdc.get(NbtKeys.EMF_FISH_RARITY.get(), PersistentDataType.STRING);
        final Float lengthFloat = pdc.get(NbtKeys.EMF_FISH_LENGTH.get(), PersistentDataType.FLOAT);
        final Integer randomIndex = pdc.get(NbtKeys.EMF_FISH_RANDOM_INDEX.get(), PersistentDataType.INTEGER);

        if (nameString == null) {
            Logging.debug("Skull does not have a fish name set. It is not a fish.");
            return null;
        }
        if (rarityString == null) {
            Logging.debug("Skull does not have a rarity set. It is not a fish.");
            return null;
        }

        RarityKey key = RarityKey.of(rarityString, nameString);
        if (key == null) {
            return null;
        }

        IFish fish = key.getFish();
        fish.setLength(lengthFloat);
        if (randomIndex != null) {
            fish.getFactory().setRandomIndex(randomIndex);
        }
        if (playerString != null) {
            try {
                fish.setFisherman(UUID.fromString(playerString));
            } catch (IllegalArgumentException exception) {
                fish.setFisherman((OfflinePlayer) null);
            }
        } else if (fisher != null) {
            fish.setFisherman(fisher);
        }

        return fish;
    }

    @Override
    public @Nullable IFish getFish(@Nullable Entity itemEntity) {
        if (!(itemEntity instanceof Item item)) {
            return null;
        }
        return getFish(item.getItemStack());
    }

    @Override
    public boolean isFish(@Nullable ItemStack item) {
        if (item == null || item.isEmpty()) {
            return false;
        }
        return NBTHolder.itemStack(item).hasKey(NbtKeys.EMF_FISH_NAME.get());
    }

    @Override
    public boolean isFish(@Nullable Skull skull) {
        if (skull == null) {
            return false;
        }
        return NBTHolder.skull(skull).hasKey(NbtKeys.EMF_FISH_NAME.get());
    }

    @Override
    public boolean isFish(@Nullable Entity itemEntity) {
        if (!(itemEntity instanceof Item item)) {
            return false;
        }
        return isFish(item.getItemStack());
    }

    /**
     * Applies fish NBT to the given item.
     */
    @Override
    public void setFishNbt(@NonNull ItemStack item, @NonNull IFish fish) {
        if (item.isEmpty()) {
            return;
        }
        NBTHolder<ItemStack> holder = NBTHolder.itemStack(item);
        setFishNbt(holder, fish);
    }

    @Override
    public void setFishNbt(@NonNull Skull skull, @NonNull IFish fish) {
        NBTHolder<Skull> holder = NBTHolder.skull(skull);
        setFishNbt(holder, fish);
    }

    @Override
    public @NonNull TreeMap<String, IRarity> getRarityMap() {
        return getItemMap();
    }

    /* Fishing Logic Methods */

    public IRarity getRandomWeightedRarity(Player fisher, double boostRate,
                                          @NonNull Set<IRarity> boostedRarities,
                                          Set<IRarity> totalRarities,
                                          @Nullable CustomRod customRod,
                                          @NonNull RequirementContext requirementContext) {
        String region = regionFor(fisher);
        List<IRarity> allowedRarities = filterByCustomRod(
                getAllowedRarities(fisher, boostRate, boostedRarities, totalRarities, requirementContext, region),
                customRod
        );

        if (allowedRarities.isEmpty()) {
            EvenMoreFish.getInstance().getLogger().severe(
                    "No rarities available for " + (fisher != null ? fisher.getName() : "N/A")
            );
            return null;
        }

        IRarity selected = selectRandomRarity(allowedRarities, boostRate, boostedRarities,
                fisher, requirementContext.getLocation(), region);
        return selected != null && isFishingAllowedInCompetition() ? selected : null;
    }

    public @Nullable IRarity getWeightedRarity(@Nullable Player fisher,
                                              @NonNull Set<IRarity> totalRarities,
                                              @NonNull ToDoubleFunction<IRarity> weightFunction,
                                              @Nullable CustomRod customRod,
                                              @NonNull RequirementContext requirementContext) {
        String region = regionFor(fisher);
        List<IRarity> allowedRarities = getAvailableRarities(fisher, totalRarities, customRod, requirementContext, region);
        if (allowedRarities.isEmpty()) {
            return null;
        }

        IRarity selected = WeightedRandom.pick(
            allowedRarities,
            rarity -> weightFunction.applyAsDouble(rarity) * MainConfig.getInstance().getRegionBoost(region, rarity.getId()),
            EvenMoreFish.RANDOM
        );
        return selected != null && isFishingAllowedInCompetition() ? selected : null;
    }

    public IFish getFish(IRarity rarity, Location location, Player player,
                        double boostRate, List<IFish> boostedFish,
                        boolean doRequirementChecks,
                        @Nullable Processor<?> processor,
                        @Nullable CustomRod customRod,
                        @NonNull RequirementContext context) {
        if (rarity == null || rarity.getOriginalFishList().isEmpty()) {
            rarity = getRandomWeightedRarity(player, 1,
                Collections.emptySet(),
                Set.copyOf(getItemMap().values()),
                customRod,
                context
            );
            if (rarity == null) return null;
        }

        final List<IFish> available = rarity.getFishList().stream()
            .filter(fish -> isFishAllowed(fish, boostRate, boostedFish, processor, customRod, context, doRequirementChecks))
            .collect(Collectors.toList());

        if (available.isEmpty()) {
            logNoFishAvailable(rarity, location, customRod);
            return null;
        }

        IFish selected = getRandomWeightedFish(available, boostRate, boostedFish);
        return isFishingAllowedInCompetition() ? selected : null;
    }

    public @Nullable IFish getWeightedFish(@Nullable IRarity rarity,
                                          @Nullable Location location,
                                          @Nullable Player player,
                                          @NonNull ToDoubleFunction<IFish> weightFunction,
                                          boolean doRequirementChecks,
                                          @Nullable Processor<?> processor,
                                          @Nullable CustomRod customRod) {
        if (rarity == null) {
            return null;
        }

        List<IFish> available = getAvailableFish(rarity, location, player, doRequirementChecks, processor, customRod);
        if (available.isEmpty()) {
            logNoFishAvailable(rarity, location, customRod);
            return null;
        }

        IFish selected = WeightedRandom.pick(
            available,
            weightFunction,
            EvenMoreFish.RANDOM
        );
        return isFishingAllowedInCompetition() ? selected : null;
    }

    public @NonNull List<IRarity> getAvailableRarities(@Nullable Player fisher,
                                                      @NonNull Set<IRarity> totalRarities,
                                                      @Nullable CustomRod customRod,
                                                      @NonNull RequirementContext requirementContext) {
        return getAvailableRarities(fisher, totalRarities, customRod, requirementContext, regionFor(fisher));
    }

    /** Uses an already resolved player-region name for consistent filtering and weight calculation. */
    public @NonNull List<IRarity> getAvailableRarities(@Nullable Player fisher,
                                                      @NonNull Set<IRarity> totalRarities,
                                                      @Nullable CustomRod customRod,
                                                      @NonNull RequirementContext requirementContext,
                                                      @Nullable String region) {
        return filterByCustomRod(
            getAllowedRarities(fisher, 1.0D, Collections.emptySet(), totalRarities, requirementContext, region),
            customRod
        );
    }

    public @Nullable IFish getRandomWeightedFish(@NonNull List<IFish> fishList, double boostRate, @Nullable List<IFish> boostedFish) {
        if (fishList.isEmpty()) return null;

        ToDoubleFunction<IFish> weightFunction = FishManager::getBaseFishWeight;
        Set<IFish> boostedSet = boostedFish != null ? new HashSet<>(boostedFish) : Collections.emptySet();

        return WeightedRandom.pick(
                fishList,
                weightFunction,
                boostRate,
                boostedSet,
                EvenMoreFish.RANDOM
        );
    }

    public @NonNull List<IFish> getAvailableFish(@NonNull IRarity rarity,
                                                @Nullable Location location,
                                                @Nullable Player player,
                                                boolean doRequirementChecks,
                                                @Nullable Processor<?> processor,
                                                @Nullable CustomRod customRod) {
        final RequirementContext context = new RequirementContext(
            location != null ? location.getWorld() : null,
            location,
            player,
            null,
            null,
            null
        );

        return rarity.getFishList().stream()
            .filter(fish -> isFishAllowedByCustomRod(fish, customRod))
            .filter(fish -> isFishAllowedByProcessor(fish, processor))
            .filter(fish -> meetsRequirements(fish, doRequirementChecks, context))
            .filter(this::isFishWithinGlobalCatchLimit)
            .filter(fish -> isFishWithinPlayerCatchLimit(fish, player))
            .collect(Collectors.toList());
    }

    public static double getBaseFishWeight(@NonNull IFish fish) {
        return fish.getWeight() == 0 ? 1.0D : fish.getWeight();
    }

    public static boolean hasRemainingCatches(int catchLimit, int caught) {
        return catchLimit <= 0 || caught < catchLimit;
    }

    private void logNoFishAvailable(IRarity rarity, Location location, CustomRod rod) {
        String biome = location != null && location.getWorld() != null ?
                location.getWorld().getBiome(location).name() : "unknown biome";

        EvenMoreFish.getInstance().getLogger().warning(() ->
                "No fish available for rarity %s at %s in biome %s (Custom Rod: %b)"
                        .formatted(
                                rarity.getId(),
                                location != null ?
                                        "x=%.1f,y=%.1f,z=%.1f".formatted(location.getX(), location.getY(), location.getZ()) :
                                        "null location",
                                biome,
                                rod != null
                        )
        );
    }

    /* Helper Methods */

    private void setFishNbt(@NonNull NBTHolder<?> holder, @NonNull IFish fish) {
        holder.setAutoSave(false);

        float length = fish.getLength();
        if (!fish.isLengthless()) {
            holder.setFloat(NbtKeys.EMF_FISH_LENGTH.get(), length);
        }

        UUID fisherman = fish.getFishermanUUID();
        if (!fish.hasFishermanDisabled() && fisherman != null) {
            holder.setString(NbtKeys.EMF_FISH_PLAYER.get(), fisherman.toString());
        }

        holder.setString(NbtKeys.EMF_FISH_NAME.get(), fish.getId());
        holder.setString(NbtKeys.EMF_FISH_RARITY.get(), fish.getRarity().getId());
        holder.setInteger(NbtKeys.EMF_FISH_RANDOM_INDEX.get(), fish.getFactory().getRandomIndex());

        holder.save();
    }

    /**
     * Loads a rarity from a config file using the internal {@link Rarity} class.
     */
    private Rarity loadRaritySafely(File file) throws InvalidConfigurationException {
        EvenMoreFish.getInstance().debug("Loading " + file.getName() + " rarity");
        return new Rarity(file);
    }

    private boolean shouldSkipRarity(IRarity rarity, Map<String, IRarity> rarityMap) {
        if (rarity.isDisabled()) {
            return true;
        }
        final String id = rarity.getId();
        if (rarityMap.containsKey(id)) {
            EvenMoreFish.getInstance().getLogger().warning(
                "Duplicate rarity ID '" + id + "' found. Skipping."
            );
            return true;
        }
        return false;
    }

    private boolean isFishAllowed(IFish fish, double boostRate, List<IFish> boostedFish,
                                  Processor<?> processor, CustomRod customRod,
                                  RequirementContext context, boolean doRequirements) {
        return isFishAllowedByCustomRod(fish, customRod) &&
            isFishBoosted(fish, boostRate, boostedFish) &&
            isFishAllowedByProcessor(fish, processor) &&
            meetsRequirements(fish, doRequirements, context) &&
            isFishWithinGlobalCatchLimit(fish) &&
            isFishWithinPlayerCatchLimit(fish, context.getPlayer());
    }

    private boolean isFishWithinGlobalCatchLimit(@NonNull IFish fish) {
        int catchLimit = fish.getGlobalCatchLimit();
        if (catchLimit <= 0 || !DatabaseUtil.isDatabaseOnline()) {
            return true;
        }

        var dataManager = EvenMoreFish.getInstance().getPluginDataManager();
        if (!dataManager.isFishStatsPreloaded()) {
            return true;
        }

        FishStats stats = dataManager.getFishStatsDataManager().peek(FishRarityKey.of(fish).toString());
        int caught = stats == null ? 0 : stats.getQuantity();
        return hasRemainingCatches(catchLimit, caught);
    }

    private boolean isFishWithinPlayerCatchLimit(@NonNull IFish fish, @Nullable Player player) {
        int catchLimit = fish.getPlayerCatchLimit();
        if (catchLimit <= 0 || !DatabaseUtil.isDatabaseOnline() || player == null) {
            return true;
        }

        PluginDataManager dataManager = EvenMoreFish.getInstance().getPluginDataManager();
        final int userId = dataManager.getUserManager().getUserId(player.getUniqueId());
        if (userId == 0) {
            EvenMoreFish.getInstance().getLogger().warning("Cannot check player catch amount because user id could not be resolved for " + player.getUniqueId());
            return true;
        }
        if (!dataManager.isUserFishStatsPreloaded(userId)) {
            return true;
        }

        UserFishStats stats = dataManager.getUserFishStatsDataManager().peek(UserFishRarityKey.of(userId, fish).toString());
        int caught = stats == null ? 0 : stats.getQuantity();
        return hasRemainingCatches(catchLimit, caught);
    }

    private boolean isFishAllowedByCustomRod(IFish fish, CustomRod rod) {
        return rod == null || rod.getAllowedFish().isEmpty() || rod.getAllowedFish().contains(fish);
    }

    private boolean isFishBoosted(IFish fish, double boostRate, List<IFish> boostedFish) {
        return boostRate == -1 || boostedFish == null || boostedFish.contains(fish);
    }

    private boolean isFishAllowedByProcessor(IFish fish, Processor<?> processor) {
        return processor == null || processor.canUseFish(fish);
    }

    private boolean meetsRequirements(IFish fish, boolean doChecks, RequirementContext context) {
        return !doChecks || fish.getRequirement().check(context);
    }

    private List<IRarity> filterByCustomRod(List<IRarity> rarities, CustomRod rod) {
        return rod != null ?
            rarities.stream().filter(r -> rod.getAllowedRarities().contains(r)).toList() :
            rarities;
    }

    private List<IRarity> getAllowedRarities(Player fisher, double boostRate,
                                            Set<IRarity> boostedRarities,
                                            Set<IRarity> totalRarities,
                                            @NonNull RequirementContext requirementContext,
                                            @Nullable String region) {
        if (fisher == null) return new ArrayList<>(totalRarities);

        return getItemMap().values().stream()
            .filter(r -> !shouldSkipRarity(r, boostRate, boostedRarities, fisher))
            .filter(r -> r.getRequirement().check(requirementContext))
            // Exclude zero factors before WeightedRandom's singleton/uniform fallback.
            .filter(r -> MainConfig.getInstance().getRegionBoost(region, r.getId()) > 0.0D)
            .toList();
    }

    private @Nullable String regionFor(@Nullable Player fisher) {
        return fisher == null ? null : FishUtils.getRegionName(fisher.getLocation());
    }

    private boolean shouldSkipRarity(IRarity rarity, double boostRate,
                                     Set<IRarity> boostedRarities, Player fisher) {
        return (boostedRarities != null && boostRate == -1 && !boostedRarities.contains(rarity)) ||
            (rarity.getPermission() != null && !fisher.hasPermission(rarity.getPermission()));
    }

    private boolean isFishingAllowedInCompetition() {
        return CompetitionManager.getInstance().isCompetitionActive() || !MainConfig.getInstance().isFishCatchOnlyInCompetition();
    }

    private IRarity selectRandomRarity(List<IRarity> rarities, double boostRate, Set<IRarity> boosted,
                                      @Nullable Player fisher, @Nullable Location location, @Nullable String region) {
        ToDoubleFunction<IRarity> externalWeight = externallyBoostedWeight(fisher, location);
        return WeightedRandom.pick(
            rarities,
            rarity -> externalWeight.applyAsDouble(rarity) * MainConfig.getInstance().getRegionBoost(region, rarity.getId()),
            boostRate,
            boosted,
            EvenMoreFish.RANDOM
        );
    }

    /**
     * The rarity weight function with any externally registered {@link RarityBoostRegistry}
     * boosts (e.g. area-of-effect fishing buffs from other plugins) multiplied in. Falls back
     * to the plain configured weight when nothing is registered or no fisher/location is known.
     */
    private ToDoubleFunction<IRarity> externallyBoostedWeight(@Nullable Player fisher, @Nullable Location location) {
        RarityBoostRegistry boosts = EMFRegistry.RARITY_BOOST;
        if (fisher == null || location == null || boosts.isEmpty()) {
            return IRarity::getWeight;
        }
        return rarity -> rarity.getWeight() * boosts.combinedMultiplier(fisher, location, rarity.getId());
    }

}
