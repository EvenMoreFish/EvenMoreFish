package com.oheers.fish.competition;

import com.oheers.fish.EvenMoreFish;
import com.oheers.fish.database.Database;
import com.oheers.fish.database.DatabaseUtil;
import com.oheers.fish.database.data.manager.DataManager;
import com.oheers.fish.database.data.strategy.impl.UserReportsSavingStrategy;
import com.oheers.fish.database.model.user.UserReport;
import com.oheers.fish.messages.ConfigMessage;
import com.oheers.fish.messages.abstracted.EMFMessage;
import com.oheers.fish.plugin.PluginDataManager;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;

import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class CompetitionUserReportPersistenceTest {

    @TempDir
    Path directory;

    @Test
    void rankedCompetitionPersistsWinnerAndAllParticipants() throws Exception {
        runCompetition(false);
    }

    @Test
    void singleWinnerCompetitionPersistsWinnerAndAllParticipants() throws Exception {
        runCompetition(true);
    }

    private void runCompetition(boolean singleWinner) throws Exception {
        EvenMoreFish pluginInstance = mock(EvenMoreFish.class);
        when(pluginInstance.getDataFolder()).thenReturn(directory.toFile());
        PluginDataManager pluginData = mock(PluginDataManager.class);
        when(pluginInstance.getPluginDataManager()).thenReturn(pluginData);
        Database database = mock(Database.class);
        when(pluginData.getDatabase()).thenReturn(database);

        Queue<Runnable> writes = new ArrayDeque<>();
        Map<String, UserReport> reports = new HashMap<>();
        DataManager<UserReport> manager = new DataManager<>(
            new UserReportsSavingStrategy(writes::add), reports::get
        );
        when(pluginData.getUserReportDataManager()).thenReturn(manager);
        Map<UUID, List<Integer>> persisted = new HashMap<>();
        doAnswer(invocation -> {
            UserReport report = invocation.getArgument(0);
            persisted.put(report.getUuid(), List.of(report.getCompetitionsWon(), report.getCompetitionsJoined()));
            return null;
        }).when(database).upsertUserReport(any(UserReport.class));

        CompetitionType type = mock(CompetitionType.class);
        when(type.isSingleReward()).thenReturn(singleWinner);
        when(type.getTypeVariable(any())).thenReturn(Component.empty());
        List<CompetitionEntry> entries = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            UUID uuid = UUID.randomUUID();
            reports.put(uuid.toString(), new UserReport(uuid, null, null, null, null, 0, i, i * 2, 0, 0, 0, 0, 0));
            CompetitionEntry entry = mock(CompetitionEntry.class);
            when(entry.getPlayer()).thenReturn(uuid);
            entries.add(entry);
        }
        // A single-winner competition uses the selected UUID, not the first entry.
        UUID winner = entries.get(singleWinner ? 1 : 0).getPlayer();

        try (MockedStatic<EvenMoreFish> plugin = mockStatic(EvenMoreFish.class);
             MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class);
             MockedStatic<DatabaseUtil> databaseUtil = mockStatic(DatabaseUtil.class)) {
            plugin.when(EvenMoreFish::getInstance).thenReturn(pluginInstance);
            databaseUtil.when(DatabaseUtil::isDatabaseOnline).thenReturn(true);
            for (CompetitionEntry entry : entries) {
                UUID uuid = entry.getPlayer();
                OfflinePlayer player = mock(OfflinePlayer.class);
                when(player.getUniqueId()).thenReturn(uuid);
                bukkit.when(() -> Bukkit.getOfflinePlayer(uuid)).thenReturn(player);
            }

            TestCompetition competition = new TestCompetition(type);
            competition.setSingleWinner(winner);
            Method processRewards = Competition.class.getDeclaredMethod("processRewards", List.class);
            processRewards.setAccessible(true);
            processRewards.invoke(competition, entries);

            // Use the real manager and saving strategy; check the queued database writes,
            // not just mutations of cached UserReport objects.
            assertEquals(entries.size(), writes.size());
            assertEquals(Map.of(), persisted);
            while (!writes.isEmpty()) {
                writes.remove().run();
            }
            for (int i = 0; i < entries.size(); i++) {
                UUID uuid = entries.get(i).getPlayer();
                assertEquals(List.of(i + (uuid.equals(winner) ? 1 : 0), i * 2 + 1), persisted.get(uuid));
                verify(database).upsertUserReport(reports.get(uuid.toString()));
            }
            verify(database, times(entries.size())).upsertUserReport(any(UserReport.class));
            verifyNoMoreInteractions(database);
        }
    }

    private static final class TestCompetition extends Competition {
        private final EMFMessage message = mock(EMFMessage.class);

        private TestCompetition(CompetitionType type) {
            super(60, type);
        }

        @Override
        public EMFMessage format(ConfigMessage configMessage) {
            return message;
        }
    }
}
