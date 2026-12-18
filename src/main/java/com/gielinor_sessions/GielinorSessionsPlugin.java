package com.gielinor_sessions;

import com.gielinor_sessions.catalogue.DiaryActivityCatalogue;
import com.gielinor_sessions.persistence.DiarySnapshot;
import com.gielinor_sessions.persistence.JsonTaskSessionStore;
import com.gielinor_sessions.persistence.PersistenceCoordinator;
import com.gielinor_sessions.player_state_domain.PlayerStateService;
import com.gielinor_sessions.player_state_domain.PlayerStatePersistenceSupport;
import com.gielinor_sessions.resources.DiaryService;
import com.gielinor_sessions.resources.achievement_diaries.AD_LUMBRIDGE_TASK;
import com.gielinor_sessions.resources.achievement_diaries.AD_TASK;
import com.gielinor_sessions.resources.achievement_diaries.widgets.AD_WIDGET_IDS;
import com.gielinor_sessions.session.TaskSession;
import com.gielinor_sessions.session.TaskSessionService;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.RolledTask;
import com.gielinor_sessions.task.TaskFilters;
import com.gielinor_sessions.task.TaskRoller;
import com.google.inject.Provides;
import java.io.IOException;
import java.time.Clock;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import javax.inject.Inject;
import javax.inject.Singleton;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.events.AccountHashChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.RuneScapeProfile;
import net.runelite.client.config.RuneScapeProfileType;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.util.Filepath;

@Slf4j
@PluginDescriptor(name = "Gielinor Sessions", internalName = "gielinor-sessions", legacyDataDirectory = "geilinor-sessions")
public class GielinorSessionsPlugin extends Plugin
{
	@Inject
	private Client client;
	@Inject
	private ClientThread clientThread;
	@Inject
	private PlayerStateService playerService;
	@Inject
	private PersistenceCoordinator persistence;
	@Inject
	private DiaryService diaryService;
	@Inject
	private JsonTaskSessionStore taskSessionStore;
	@Inject
	private TaskSessionService taskSessions;

	private final TaskRoller taskRoller = new TaskRoller(new Random());

	private boolean initializePlayerState;
	private boolean playerStateInitialized;
	private boolean persistenceReady;
	private String activeAccountName;
	private long accountGeneration;
	private final Map<AD_TASK, Boolean> observedSinceLogin = new HashMap<>();

	@Override
	protected void startUp() throws IOException
	{
		initializePlayerState = client.getGameState() == GameState.LOGGED_IN;
		playerStateInitialized = false;
		persistenceReady = false;
		activeAccountName = null;
		Filepath directory = getPluginDirectory();
		persistence.start(directory);
		taskSessionStore.start(directory);
		taskSessions.start();
		log.debug("Gielinor Sessions started");
	}

	@Override
	protected void shutDown()
	{
		taskSessions.stop();
		saveActivePlayer();
		clearActivePlayer();
		persistence.stop();
		log.debug("Gielinor Sessions stopped");
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged event)
	{
		GameState state = event.getGameState();
		if (state != GameState.LOGGED_IN && state != GameState.LOADING)
		{
			taskSessions.suspend();
		}
		if (event.getGameState() == GameState.LOGGED_IN)
		{
			initializePlayerState = true;
		}
		else if (event.getGameState() == GameState.LOGIN_SCREEN)
		{
			saveActivePlayer();
			clearActivePlayer();
		}
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (activateTaskProfile())
		{
			taskSessions.current().ifPresent(this::seedSkillBaseline);
			taskSessions.tick();
		}
		if (!initializePlayerState || client.getGameState() != GameState.LOGGED_IN
		    || client.getLocalPlayer() == null || client.getLocalPlayer().getName() == null)
		{
			return;
		}

		String accountName = client.getLocalPlayer().getName();
		if (playerStateInitialized)
		{
			if (accountName != null && accountName.equals(activeAccountName))
			{
				initializePlayerState = false;
				return;
			}
			saveActivePlayer();
			clearActivePlayer();
		}

		playerService.init();
		activeAccountName = accountName;
		playerStateInitialized = true;
		initializePlayerState = false;
		final long generation = ++accountGeneration;
		persistence.load(accountName, (loadedAccount, snapshot) -> {
			if (generation != accountGeneration || !playerStateInitialized
			    || !loadedAccount.equals(activeAccountName))
			{
				return;
			}
			if (snapshot == null)
			{
				log.warn("[PLAYER LOAD] Failed; saving disabled for this account session");
				persistenceReady = false;
				return;
			}
			PlayerStatePersistenceSupport.mergeLoadedDiaries(
			    playerService.getPlayerState(), snapshot, observedSinceLogin);
			persistenceReady = true;
			if (!observedSinceLogin.isEmpty())
			{
				persistence.saveSoon(activeAccountName,
				    new DiarySnapshot(playerService.getPlayerState().getAchievementDiaryStatus()));
			}
		});
	}

	@Subscribe
	public void onWidgetLoaded(WidgetLoaded event)
	{
		if (event.getGroupId() != AD_WIDGET_IDS.GROUP)
			return;
		long generation = accountGeneration;
		clientThread.invokeLater(() -> {
			if (generation != accountGeneration || !playerStateInitialized || client.getGameState() != GameState.LOGGED_IN)
				return;
			Map<AD_TASK, Boolean> before = new HashMap<>(
			    playerService.getPlayerState().getAchievementDiaryStatus());
			Map<AD_TASK, Boolean> observed = playerService.updateAchievementDiaries();
			if (activateTaskProfile())
			{
				observed.forEach((task, complete) -> {
					if (complete && task instanceof AD_LUMBRIDGE_TASK)
					{
						taskSessions.observeComplete(CompletionSignal.Type.DIARY_TASK_STATUS, ((AD_LUMBRIDGE_TASK) task).name());
					}
				});
			}
			Map<AD_TASK, Boolean> after = playerService.getPlayerState().getAchievementDiaryStatus();
			if (!before.equals(after))
			{
				for (Map.Entry<AD_TASK, Boolean> item : after.entrySet())
				{
					if (!item.getValue().equals(before.get(item.getKey())))
					{
						observedSinceLogin.put(item.getKey(), item.getValue());
					}
				}
				if (persistenceReady)
				{
					persistence.saveSoon(activeAccountName, new DiarySnapshot(after));
				}
			}
		});
	}

	/**
	 * Rolls from current client-thread observations. An absent diary page or unrecognized
	 * task remains unverified, even if a previous session cached an incomplete result.
	 */
	public TaskRoller.Result rollTask(TaskFilters filters)
	{
		if (!client.isClientThread())
		{
			throw new IllegalStateException("Tasks must be rolled on the client thread");
		}
		Player player = client.getLocalPlayer();
		if (!playerStateInitialized || initializePlayerState || client.getGameState() != GameState.LOGGED_IN
		    || player == null || !activeAccountName.equals(player.getName()))
		{
			return TaskRoller.Result.empty(TaskRoller.EmptyReason.PLAYER_STATE_UNAVAILABLE);
		}

		playerService.refreshSkillSnapshot();
		Map<AD_TASK, Boolean> observed = diaryService.observeAchievementDiaries();
		boolean membersWorld = client.getWorldType().contains(WorldType.MEMBERS);
		return taskRoller.roll(DiaryActivityCatalogue.entries(), playerService.getPlayerState(), filters,
		    activity -> DiaryActivityCatalogue.availability(activity, membersWorld, observed,
		        diaryService::isGroupCompleted));
	}

	@Subscribe
	public void onStatChanged(StatChanged event)
	{
		if (activateTaskProfile())
		{
			taskSessions.observeSkillXp(event.getSkill().name(), event.getXp());
		}
		playerService.updateSkill(
		    event.getSkill(),
		    event.getLevel(),
		    event.getXp());
	}

	@Subscribe
	public void onAccountHashChanged(AccountHashChanged event)
	{
		taskSessions.suspend();
	}

	public boolean acceptTask(RolledTask task)
	{
		requireSessionClientThread();
		if (!activateTaskProfile())
		{
			return false;
		}
		CompletionSignal signal = task.getCompletionSignal();
		switch (signal.getType())
		{
			case SKILL_XP_GAIN:
			case EXACT_SKILL_XP_GAIN:
				Integer baseline = readSkillCounter(signal);
				return baseline != null && taskSessions.accept(task, baseline);
			case ELAPSED_TIME:
			case DIARY_TASK_STATUS:
				return taskSessions.accept(task, null);
			default:
				return false;
		}
	}

	public Optional<TaskSession> currentTaskSession()
	{
		requireSessionClientThread();
		return activateTaskProfile() ? taskSessions.current() : Optional.empty();
	}

	private void requireSessionClientThread()
	{
		if (!client.isClientThread())
		{
			throw new IllegalStateException("Task sessions must be accessed on the client thread");
		}
	}

	private boolean activateTaskProfile()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return false;
		}
		Player player = client.getLocalPlayer();
		long hash = client.getAccountHash();
		if (player == null || player.getName() == null || hash == RuneScapeProfile.ACCOUNT_HASH_INVALID)
		{
			taskSessions.suspend();
			return false;
		}
		RuneScapeProfileType profileType = RuneScapeProfileType.getCurrent(client);
		taskSessions.activate(profileType.name().toLowerCase(Locale.ROOT) + "-" + Long.toUnsignedString(hash, 16));
		return true;
	}

	private void seedSkillBaseline(TaskSession session)
	{
		if (session.getStatus() != TaskSession.Status.ACTIVE || session.getLastCounter() != null)
		{
			return;
		}
		CompletionSignal signal = session.getTask().getCompletionSignal();
		switch (signal.getType())
		{
			case SKILL_XP_GAIN:
			case EXACT_SKILL_XP_GAIN:
				Integer counter = readSkillCounter(signal);
				if (counter != null)
				{
					taskSessions.observeSkillXp(skillId(signal), counter);
				}
				break;
			default:
				break;
		}
	}

	private Integer readSkillCounter(CompletionSignal signal)
	{
		try
		{
			int counter = client.getSkillExperience(Skill.valueOf(skillId(signal)));
			return counter < 0 ? null : counter;
		}
		catch (IllegalArgumentException e)
		{
			return null;
		}
	}

	private static String skillId(CompletionSignal signal)
	{
		return signal.getType() == CompletionSignal.Type.EXACT_SKILL_XP_GAIN
		    ? signal.getSkillId() : signal.getTargetId();
	}

	private void saveActivePlayer()
	{
		if (playerStateInitialized && persistenceReady && activeAccountName != null)
		{
			persistence.saveNow(activeAccountName,
			    new DiarySnapshot(playerService.getPlayerState().getAchievementDiaryStatus()));
		}
	}

	private void clearActivePlayer()
	{
		accountGeneration++;
		initializePlayerState = false;
		playerStateInitialized = false;
		persistenceReady = false;
		activeAccountName = null;
		observedSinceLogin.clear();
	}

	@Provides
	@Singleton
	TaskSessionService provideTaskSessions(JsonTaskSessionStore store)
	{
		return new TaskSessionService(store, System::nanoTime, Clock.systemUTC());
	}

	@Provides
	GielinorSessionsConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(GielinorSessionsConfig.class);
	}
}
