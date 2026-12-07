package com.oheers.fish.competition;

import com.oheers.fish.EvenMoreFish;
import com.oheers.fish.FishUtils;
import com.oheers.fish.api.EMFCompetitionEndEvent;
import com.oheers.fish.api.EMFCompetitionStartEvent;
import com.oheers.fish.api.Logging;
import com.oheers.fish.competition.types.SpecificFishCompetitionType;
import com.oheers.fish.competition.types.SpecificRarityCompetitionType;
import com.oheers.fish.config.ConfigBase;
import com.oheers.fish.api.fishing.items.IFish;
import com.oheers.fish.api.fishing.items.IRarity;
import com.oheers.fish.api.reward.Reward;
import com.oheers.fish.api.utils.Scheduling;
import com.oheers.fish.competition.configs.CompetitionFile;
import com.oheers.fish.competition.leaderboard.Leaderboard;
import com.oheers.fish.competition.timer.CompetitionBackupTimer;
import com.oheers.fish.competition.timer.CompetitionTimer;
import com.oheers.fish.config.MainConfig;
import com.oheers.fish.config.MessageConfig;
import com.oheers.fish.database.DatabaseUtil;
import com.oheers.fish.database.data.manager.DataManager;
import com.oheers.fish.database.model.CompetitionReport;
import com.oheers.fish.database.model.user.UserReport;
import com.oheers.fish.messages.ConfigMessage;
import com.oheers.fish.messages.EMFListMessage;
import com.oheers.fish.messages.EMFSingleMessage;
import com.oheers.fish.messages.abstracted.EMFMessage;
import dev.dejvokep.boostedyaml.YamlDocument;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.ApiStatus;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;

public class Competition {

    private static final CompetitionManager manager = CompetitionManager.getInstance();

    protected Leaderboard leaderboard;
    private @Nullable CompetitionType competitionType;
    private String competitionName;
    protected boolean adminStarted = false;
    private EMFMessage startMessage;
    protected long maxDuration;
    protected long timeLeft;
    private CompetitionBossbar statusBar;
    private Long epochStartTime;
    private Long epochStartTimeMillis;
    private LocalDateTime startTime;
    private final List<Long> alertTimes;
    private final Map<Integer, List<Reward>> rewards;
    private int playersNeeded;
    private Sound startSound;
    private CompetitionTimer timingSystem;
    private CompetitionBackupTimer backupSystem;
    private CompetitionFile competitionFile;
    private final @Nullable String configuredTypeKey;
    private int numberNeeded = 0;
    private UUID singleWinner = null;
    private final CompetitionScoreGate scoreGate = new CompetitionScoreGate();

    public Competition(final @NonNull CompetitionFile competitionFile) {
        this(competitionFile, true);
    }

    Competition(final @NonNull CompetitionFile competitionFile, boolean resolveTypeNow) {
        this.competitionFile = competitionFile;
        this.competitionName = competitionFile.getId();
        this.playersNeeded = competitionFile.getPlayersNeeded();
        this.startSound = competitionFile.getStartSound();
        this.maxDuration = competitionFile.getDuration() * 60L;
        this.timeLeft = this.maxDuration;
        this.alertTimes = competitionFile.getAlertTimes();
        this.rewards = competitionFile.getRewards();
        this.numberNeeded = competitionFile.getNumberNeeded();

        CompetitionType configuredType = competitionFile.getType();
        this.configuredTypeKey = configuredType == null ? null : configuredType.getKey();
        // Resume restores the exact resolved type before begin(), without drawing here.
        this.competitionType = resolveTypeNow ? resolveType(competitionFile, this, configuredType) : null;
    }

    private static @Nullable CompetitionType resolveType(@NonNull CompetitionFile file, @NonNull Competition competition, @Nullable CompetitionType type) {
        if (type == null) {
            Logging.warn("Invalid competition: " + file.getId() + " has an invalid competition type.");
            return null;
        }
        if (type instanceof CompetitionType.Random random) {
            return new CompetitionType.Forwarding(random, random.getRandomType(competition));
        }
        return type.freshInstance();
    }

    /**
     * @return A valid bossbar for this competition. Null if it should not be shown.
     */
    private @NonNull CompetitionBossbar createBossbar() {
        CompetitionBossbar bar = new CompetitionBossbar();
        bar.setShouldShow(competitionFile.shouldShowBossbar());
        bar.setColour(competitionFile.getBossbarColour());

        EMFSingleMessage prefix = competitionFile.getBossbarPrefix();

        IRarity selectedRarity = getSelectedRarity();
        if (selectedRarity != null) {
            prefix.setRarity(selectedRarity.getDisplayName());
        }
        IFish selectedFish = getSelectedFish();
        if (selectedFish != null) {
            prefix.setRarity(selectedFish.getRarity().getDisplayName());
            prefix.setVariable("{fish}", selectedFish.getDisplayName());
        }
        if (competitionType != null) {
            bar.setPrefix(prefix, competitionType);
        }
        return bar;
    }

    public Competition(final long duration, final @NonNull CompetitionType type) {
        this.maxDuration = duration;
        this.alertTimes = new ArrayList<>();
        this.rewards = new HashMap<>();
        this.competitionType = type;
        this.configuredTypeKey = type.getKey();
    }

    /**
     * Sets the maximum duration of the competition in seconds.
     * @param durationSeconds The maximum duration of the competition in seconds.
     */
    public void setMaxDuration(long durationSeconds) {
        this.maxDuration = durationSeconds;
    }

    /**
     * Sets the time left in the competition in seconds.
     * @param durationSeconds The time left of the competition in seconds.
     */
    public void setTimeLeft(long durationSeconds) {
        this.timeLeft = durationSeconds;
    }

    /**
     * Combines {@link #setMaxDuration(long)} and {@link #setTimeLeft(long)}.
     * @param durationSeconds The time left of the competition in seconds.
     */
    public void setTime(long durationSeconds) {
        setMaxDuration(durationSeconds);
        setTimeLeft(durationSeconds);
    }

    /**
     * Adds more time to this competition.
     * @param durationSeconds The duration to add in seconds.
     */
    public void addTime(long durationSeconds) {
        this.maxDuration += durationSeconds;
        this.timeLeft += durationSeconds;
    }

    public boolean isPlayerRequirementMet() {
        return EvenMoreFish.getInstance().getVisibleOnlinePlayers().size() >= playersNeeded;
    }

    public boolean begin() {
        // Don't start a comp with no duration.
        if (maxDuration <= 0) {
            Logging.warn("Tried to start a competition with an invalid duration: " + competitionFile.getId());
            return false;
        }
        if (timeLeft <= 0) {
            Logging.warn("Tried to start a competition that has already ended.");
            return false;
        }
        try {
            if (!isAdminStarted() && !isPlayerRequirementMet()) {
                ConfigMessage.NOT_ENOUGH_PLAYERS.getMessage().broadcast();
                return false;
            }

            if (competitionType == null) {
                Logging.warn("Cannot start competition " + competitionName + ": Invalid CompetitionType.");
                return false;
            }

            if (!competitionType.isUsable(this)) {
                return false;
            }

            // Sets the active competition to this one. If another competition is active, it will be ended.
            manager.setActive(this);

            if (this.leaderboard == null) {
                this.leaderboard = new Leaderboard(competitionType);
            }

            if (this.statusBar == null) {
                this.statusBar = createBossbar();
            }
            statusBar.show();

            if (epochStartTime == null) {
                setStartTime(Instant.now());
            }
            scoreGate.start();
            initTimer();
            announceBegin();
            EMFCompetitionStartEvent startEvent = new EMFCompetitionStartEvent(this);
            Bukkit.getServer().getPluginManager().callEvent(startEvent);

            // Execute start commands
            getCompetitionFile().getStartCommands().forEach(command -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command));
            return true;
        } catch (Exception ex) {
            Logging.error("An exception was thrown while starting the competition.", ex);
            end(true);
            return false;
        }
    }

    public void end(boolean startFail) {
        end(startFail, false);
    }

    public void end(boolean startFail, boolean save) {
        List<CompetitionEntry> finalEntries = scoreGate.close(() -> leaderboard == null
            ? List.of()
            : leaderboard.getEntries().stream().map(CompetitionEntry::snapshot).toList());
        if (finalEntries == null) {
            return;
        }

        try {
            finish(startFail, save, finalEntries);
        } finally {
            scoreGate.markEnded();
        }
    }

    private void finish(boolean startFail, boolean save, List<CompetitionEntry> finalEntries) {
        if (timingSystem != null) {
            timingSystem.stop();
        }
        if (backupSystem != null) {
            backupSystem.stop();
        }
        if (statusBar != null) {
            statusBar.hide();
        }

        if (startFail) {
            if (manager.activeCompetition == this) {
                manager.activeCompetition = null;
            }
            return;
        }

        if (save && MainConfig.getInstance().shouldCompetitionResume()) {
            saveToFile();
            return;
        }

        try {
            // Delete the backup file in case it still exists for whatever reason.
            CompetitionManager.dataFile.delete();
            fireEndEvent();
            notifyPlayers(finalEntries);
            processRewards(finalEntries);
            resetCompetitionTypeIfForwarding();
            updateDatabase(finalEntries);
            leaderboard.clear();
        } catch (Exception exception) {
            EvenMoreFish.getInstance().getLogger().log(
                Level.SEVERE,
                "An exception was thrown while the competition was being ended!",
                exception
            );
        } finally {
            // Always set timeLeft to 0.
            this.timeLeft = 0;
            if (manager.activeCompetition == this) {
                manager.activeCompetition = null;
                manager.checkHeldCompetition();
            }
        }
    }

    private void fireEndEvent() {
        EMFCompetitionEndEvent endEvent = new EMFCompetitionEndEvent(this);
        endEvent.callEvent();
    }

    private void notifyPlayers(List<CompetitionEntry> finalEntries) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            ConfigMessage.COMPETITION_END.getMessage().send(player);
            sendLeaderboard(player, finalEntries);
        }
    }

    private void processRewards(List<CompetitionEntry> finalEntries) {
        if (competitionType == null) {
            return;
        }
        if (competitionType.isSingleReward()) {
            if (singleWinner == null) {
                Logging.warn("Single-winner competition ended without a winner.");
                return;
            }
            singleReward(singleWinner, finalEntries);
        } else {
            handleRewards(finalEntries);
        }
    }

    private void resetCompetitionTypeIfForwarding() {
        if (competitionType instanceof CompetitionType.Forwarding forwarding) {
            competitionType = forwarding.getRandom();
        }
    }

    private void updateDatabase(List<CompetitionEntry> finalEntries) {
        if (!DatabaseUtil.isDatabaseOnline()) {
            return;
        }

        EvenMoreFish plugin = EvenMoreFish.getInstance();
        CompetitionReport report = new CompetitionReport(competitionName, finalEntries, startTime, LocalDateTime.now());
        plugin.getPluginDataManager().getCompetitionDataManager().update(report.getRunId().toString(), report);

    }

    // Starts a TimerTask to decrease the time left by 1s each second
    private void initTimer() {
        CompetitionTimer timer = new CompetitionTimer(this);
        timer.start();
        this.timingSystem = timer;

        // Also init the backup timer if enabled.
        if (MainConfig.getInstance().isCompetitionBackupEnabled()) {
            CompetitionBackupTimer backupTimer = new CompetitionBackupTimer(this);
            backupTimer.start();
            this.backupSystem = backupTimer;
        }
    }

    /**
     * Checks for scheduled alerts and whether the competition should end for each second - this is called automatically
     * by the competition ticker every 20 ticks.
     *
     * @param timeLeft How many seconds are left for the competition.
     * @return true if the competition is ending, false if not.
     */
    private boolean processCompetitionSecond(long timeLeft) {
        if (alertTimes.contains(timeLeft)) {
            EMFMessage message = format(ConfigMessage.TIME_ALERT);
            message.broadcast();
        } else if (timeLeft <= 0) {
            end(false);
            return true;
        }
        return false;
    }

    public @NonNull EMFMessage format(@NonNull ConfigMessage configMessage) {
        return format(configMessage.getMessage());
    }

    public @NonNull EMFMessage format(@NonNull Component message) {
        return format(EMFSingleMessage.of(message));
    }

    public @NonNull EMFMessage format(@NonNull EMFMessage message) {
        if (competitionType == null) {
            Logging.warn("Cannot format a Competition message: Invalid CompetitionType.");
            return EMFSingleMessage.empty();
        }
        message.setTimeFormatted(FishUtils.timeFormat(timeLeft));
        message.setTimeRaw(FishUtils.timeRaw(timeLeft));
        message.setCompetitionType(competitionType.getTypeVariable(this));

        if (numberNeeded <= 0) {
            return message;
        }

        message.setAmount(numberNeeded);
        // Specific Rarity
        IRarity selectedRarity = getSelectedRarity();
        if (selectedRarity != null) {
            message.setRarity(selectedRarity);
            return message;
        }
        IFish selectedFish = getSelectedFish();
        if (selectedFish != null) {
            message.setRarity(selectedFish.getRarity());
            message.setFishCaught(selectedFish);
        }
        return message;
    }

    public boolean decreaseTime() {
        if (processCompetitionSecond(timeLeft)) {
            return true;
        }
        timeLeft--;
        return false;
    }

    public void applyToLeaderboard(IFish fish, Player fisher) {
        UUID uuid = fisher.getUniqueId();
        // Ensure this is executed on the global scheduler to avoid CMEs.
        Scheduling.getInstance().runTask(() -> {
            scoreGate.acceptScore(() -> manager.getActiveCompetition() == this && competitionType != null,
                () -> competitionType.applyToLeaderboard(fish, uuid, leaderboard, this));
        });
    }

    public void announceBegin() {
        getStartMessage().broadcast();
        if (startSound != null) {
            Bukkit.getOnlinePlayers().forEach(player -> player.playSound(startSound, Sound.Emitter.self()));
        }
    }

    public void sendLeaderboard(@NonNull CommandSender sender) {
        if (manager.getActiveCompetition() != this) {
            ConfigMessage.NO_COMPETITION_RUNNING.getMessage().send(sender);
            return;
        }
        sendLeaderboard(sender, leaderboard.getEntries());
    }

    private void sendLeaderboard(@NonNull CommandSender sender, List<CompetitionEntry> entries) {
        if (entries.isEmpty()) {
            ConfigMessage.NO_FISH_CAUGHT.getMessage().send(sender);
            return;
        }

        List<String> competitionColours = competitionFile.getLeaderboardColours();

        EMFMessage leaderboardMessage = buildLeaderboardMessage(entries, competitionColours);
        leaderboardMessage.send(sender);

        EMFMessage message = ConfigMessage.LEADERBOARD_TOTAL_PLAYERS.getMessage();
        message.setAmount(Integer.toString(entries.size()));
        message.send(sender);
    }

    private @NonNull EMFListMessage buildLeaderboardMessage(List<CompetitionEntry> entries, List<String> competitionColours) {
        if (competitionType == null) {
            Logging.warn("Cannot fetch leaderboard message: Invalid CompetitionType.");
            return EMFListMessage.empty();
        }
        if (entries == null) {
            entries = List.of();
        }

        int maxCount = MessageConfig.getInstance().getLeaderboardCount();

        List<Component> leaderboard = new ArrayList<>();
        int pos = 0;

        for (CompetitionEntry entry : entries) {
            pos++;
            // If we're out of colours or the max count is reached, break the loop
            if (pos > competitionColours.size() || pos > maxCount) {
                break;
            }

            // Get the leaderboard message with length/amount defined
            EMFSingleMessage message = EMFSingleMessage.of(competitionType.formatLeaderboardEntry(entry));

            // Format remaining variables
            OfflinePlayer player = Bukkit.getOfflinePlayer(entry.getPlayer());

            String name = FishUtils.getPlayerNameOrDefault(player, "Unknown Player");
            EMFSingleMessage colour = EMFSingleMessage.fromString(competitionColours.get(pos - 1));
            colour.setVariable("{name}", name);

            // {pos_colour} to empty, {player} to new colour
            message.setVariable("{pos_colour}", "");
            message.setVariable("{player}", colour);
            message.setPlayer(player);

            message.setPosition(Integer.toString(pos));
            message.setRarity(entry.getFish().getRarity().getDisplayName());
            message.setFishCaught(entry.getFish().getDisplayName());

            leaderboard.add(message.getComponentMessage());
        }

        return EMFListMessage.ofList(leaderboard);
    }

    private void handleDatabaseUpdates(CompetitionEntry entry, boolean isTopEntry) {
        if (!DatabaseUtil.isDatabaseOnline()) {
            return;
        }

        DataManager<UserReport> userReportDataManager = EvenMoreFish.getInstance().getPluginDataManager().getUserReportDataManager();
        UserReport userReport = userReportDataManager.get(String.valueOf(entry.getPlayer()));
        if (userReport == null) {
            EvenMoreFish.getInstance().getLogger().severe("Could not fetch User Report for " + entry.getPlayer() + ", their data has not been modified.");
            return;
        }

        if (isTopEntry) {
            userReport.incrementCompetitionsWon(1);
        }

        userReport.incrementCompetitionsJoined(1);
        userReportDataManager.update(String.valueOf(entry.getPlayer()), userReport);
    }

    private void handleRewards(List<CompetitionEntry> entries) {
        if (entries.isEmpty()) {
            ConfigMessage.NO_WINNERS.getMessage().broadcast();
            return;
        }

        int rewardPlace = 1;

        CompetitionEntry topEntry = entries.getFirst();
        if (DatabaseUtil.isDatabaseOnline() && !entries.isEmpty()) {
            handleDatabaseUpdates(topEntry, true); // Top entry
        }

        for (CompetitionEntry entry : entries) {
            OfflinePlayer player = Bukkit.getOfflinePlayer(entry.getPlayer());

            // Does the player's place have reward?
            if (rewards.containsKey(rewardPlace)) {
                rewards.get(rewardPlace).forEach(reward -> reward.give(player, null));
            } else {
                // Default to participation reward if not.
                List<Reward> participation = rewards.get(-1);
                if (participation != null) {
                    participation.forEach(reward -> reward.give(player, null));
                }
            }

            // Checking if the top entry is this one, as we handle database for the top entry above.
            if (!topEntry.getPlayer().equals(entry.getPlayer())) {
                handleDatabaseUpdates(entry, false);
            }

            // Increment the place
            rewardPlace++;
        }
    }

    private void singleReward(UUID winner, List<CompetitionEntry> finalEntries) {
        if (competitionType == null) {
            return;
        }
        OfflinePlayer player = Bukkit.getOfflinePlayer(winner);

        EMFMessage message = format(ConfigMessage.COMPETITION_SINGLE_WINNER);
        message.setPlayer(player);
        message.setCompetitionType(competitionType.getTypeVariable(this));

        message.broadcast();

        for (Reward reward : rewards.getOrDefault(1, List.of())) {
            reward.give(player, null);
        }

        // Handle database updates for all entries. This was originally missed.

        CompetitionEntry entry = finalEntries.stream()
            .filter(e -> e.getPlayer().equals(player.getUniqueId()))
            .findFirst().orElse(null);
        handleDatabaseUpdates(entry, true);

        finalEntries.forEach(e -> {
            if (e.getPlayer().equals(player.getUniqueId())) {
                return;
            }
            handleDatabaseUpdates(e, false);
        });
    }

    public @NonNull CompetitionBossbar getStatusBar() {
        return this.statusBar;
    }

    public @Nullable CompetitionType getCompetitionType() {
        return competitionType;
    }

    public void setNumberNeeded(int numberNeeded) {
        this.numberNeeded = numberNeeded;
    }

    public int getLeaderboardSize() {
        return leaderboard.getSize();
    }

    public @NonNull Leaderboard getLeaderboard() {
        return leaderboard;
    }

    public @NonNull EMFMessage getStartMessage() {
        if (competitionType == null) {
            Logging.warn("Cannot fetch competition start message: Invalid CompetitionType.");
            return EMFSingleMessage.empty();
        }
        if (startMessage == null) {
            startMessage = ConfigMessage.COMPETITION_START.getMessage();
            startMessage.setCompetitionType(competitionType.getTypeVariable(this));
        }
        return startMessage;
    }

    public @NonNull String getCompetitionName() {
        return competitionName;
    }

    public @Nullable LocalDateTime getStartTime() {
        return startTime;
    }

    public void setStartTime(@NonNull Instant instant) {
        this.epochStartTime = instant.getEpochSecond();
        this.epochStartTimeMillis = instant.toEpochMilli();
        this.startTime = LocalDateTime.ofInstant(instant, ZoneId.systemDefault());
    }

    public @Nullable Long getEpochStartTime() {
        return epochStartTime;
    }

    public @NonNull CompetitionFile getCompetitionFile() {
        return this.competitionFile;
    }

    public void setCompetitionType(@Nullable CompetitionType competitionType) {
        this.competitionType = competitionType;
    }

    public @Nullable IFish getSelectedFish() {
        CompetitionType resolved = getResolvedType();
        return (resolved instanceof SpecificFishCompetitionType specific) ? specific.getSelectedFish() : null;
    }

    public @Nullable IRarity getSelectedRarity() {
        CompetitionType resolved = getResolvedType();
        return (resolved instanceof SpecificRarityCompetitionType specific) ? specific.getSelectedRarity() : null;
    }

    private @Nullable CompetitionType getResolvedType() {
        return competitionType instanceof CompetitionType.Forwarding forwarding
            ? forwarding.getResolvedType() : competitionType;
    }

    public int getNumberNeeded() {
        return numberNeeded;
    }

    public boolean isAdminStarted() {
        return adminStarted;
    }

    public void setAdminStarted(boolean adminStarted) {
        this.adminStarted = adminStarted;
    }

    public long getTimeLeft() {
        return this.timeLeft;
    }

    /**
     * @return The configured max duration.
     */
    public long getMaxDuration() {
        return this.maxDuration;
    }

    public void setSingleWinner(@Nullable UUID winner) {
        this.singleWinner = winner;
    }

    @ApiStatus.Experimental
    public void saveToFile() {
        EvenMoreFish plugin = EvenMoreFish.getInstance();
        ConfigBase base = new ConfigBase(CompetitionManager.dataFile, plugin, false);

        YamlDocument config = base.getConfig();
        config.set("comp-id", getCompetitionFile().getId());
        config.set("total-duration", maxDuration);
        config.set("time-left", timeLeft);
        CompetitionResumeSnapshot snapshot = createResumeSnapshot();
        if (snapshot != null) {
            snapshot.write(config);
        }
        if (epochStartTime != null) {
            config.set("start-time", epochStartTime);
        }
        for (CompetitionEntry entry : leaderboard.getEntries()) {
            UUID uuid = entry.getPlayer();
            config.set("leaderboard." + uuid + ".fish", entry.getFish().getRarityKey().toString());
            config.set("leaderboard." + uuid + ".value", entry.getValue());
            config.set("leaderboard." + uuid + ".time", entry.getTime());
        }
        base.save();
    }

    @Nullable CompetitionResumeSnapshot createResumeSnapshot() {
        CompetitionType resolved = getResolvedType();
        if (configuredTypeKey == null || resolved == null || epochStartTimeMillis == null) {
            return null;
        }
        boolean configuredSupportsResume = competitionType instanceof CompetitionType.Forwarding forwarding
            ? forwarding.getRandom().supportsResume() : resolved.supportsResume();
        return new CompetitionResumeSnapshot(configuredTypeKey, resolved.getKey(), numberNeeded,
            epochStartTimeMillis, configuredSupportsResume && resolved.supportsResume(), resolved.saveResumeState());
    }

}
