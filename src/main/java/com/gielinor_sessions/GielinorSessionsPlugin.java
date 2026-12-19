package com.gielinor_sessions;

import com.gielinor_sessions.catalogue.BossActivity;
import com.gielinor_sessions.catalogue.BossKillCounters;
import com.gielinor_sessions.catalogue.DiaryActivityCatalogue;
import com.gielinor_sessions.catalogue.QuestActivity;
import com.gielinor_sessions.catalogue.SkillingActivity;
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
import com.gielinor_sessions.task.ActivityDefinition;
import com.gielinor_sessions.task.CompletionSignal;
import com.gielinor_sessions.task.RolledTask;
import com.gielinor_sessions.task.TaskFilters;
import com.gielinor_sessions.task.TaskRoller;
import com.gielinor_sessions.task.TaskType;
import com.gielinor_sessions.task.requirement.Requirement.Status;
import com.gielinor_sessions.ui.GielinorSessionsPanel;
import com.gielinor_sessions.ui.TaskOffer;
import com.gielinor_sessions.ui.TaskPanelView;
import com.google.inject.Provides;
import java.io.IOException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Random;
import javax.inject.Inject;
import javax.inject.Singleton;
import javax.swing.SwingUtilities;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Player;
import net.runelite.api.Quest;
import net.runelite.api.QuestState;
import net.runelite.api.Skill;
import net.runelite.api.WorldType;
import net.runelite.api.events.AccountHashChanged;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.StatChanged;
import net.runelite.api.events.VarbitChanged;
import net.runelite.api.events.WidgetLoaded;
import net.runelite.api.events.WorldChanged;
import net.runelite.api.gameval.VarPlayerID;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.config.RuneScapeProfile;
import net.runelite.client.config.RuneScapeProfileType;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;
import net.runelite.client.util.Filepath;

@Slf4j
@PluginDescriptor(name = "Gielinor Sessions", internalName = "gielinor-sessions", legacyDataDirectory = "geilinor-sessions")
public class GielinorSessionsPlugin extends Plugin
{
	private static final int QUEST_REFRESH_TICKS = 10;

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
	@Inject
	private ClientToolbar clientToolbar;

	private volatile PanelBinding panel;
	private PanelBinding lastPanel;
	private TaskPanelView lastView;
	private TaskOffer offer;
	private long offerSequence;
	private long offerGeneration;
	private String offerNotice = "";

	private final TaskRoller taskRoller = new TaskRoller(new Random());

	private boolean initializePlayerState;
	private boolean playerStateInitialized;
	private boolean persistenceReady;
	private String activeAccountName;
	private long accountGeneration;
	private boolean questCheckPending;
	private long observedQuestInstance;
	private Quest activeQuest;
	private int ticksSinceQuestCheck;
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
		PanelBinding binding = new PanelBinding();
		panel = binding;
		clientToolbar.addNavigation(binding.navigation);
		log.debug("Gielinor Sessions started");
	}

	@Override
	protected void shutDown()
	{
		PanelBinding binding = panel;
		panel = null;
		if (binding != null)
		{
			clientToolbar.removeNavigation(binding.navigation);
		}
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
		if (state != GameState.LOGGED_IN)
		{
			invalidateOffer();
		}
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
		publishPanel(false);
	}

	@Subscribe
	public void onGameTick(GameTick event)
	{
		if (activateTaskProfile())
		{
			taskSessions.current().ifPresent(this::refreshCounterProgress);
			refreshQuestProgress();
			taskSessions.tick();
		}
		publishPanel(false);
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

	public TaskRoller.Result rollTask(TaskFilters filters)
	{
		requireSessionClientThread();
		RollInputs inputs = readRollInputs(filters);
		return inputs == null ? TaskRoller.Result.empty(TaskRoller.EmptyReason.PLAYER_STATE_UNAVAILABLE)
		    : rollTask(filters, inputs);
	}

	private TaskRoller.Result rollTask(TaskFilters filters, RollInputs inputs)
	{
		return taskRoller.roll(inputs.catalogue, playerService.getPlayerState(), filters,
		    activity -> availability(activity, inputs));
	}

	private RollInputs readRollInputs(TaskFilters filters)
	{
		Player player = client.getLocalPlayer();
		if (!playerStateInitialized || initializePlayerState || client.getGameState() != GameState.LOGGED_IN
		    || player == null || !activeAccountName.equals(player.getName()))
		{
			return null;
		}

		playerService.refreshSkillSnapshot();
		boolean membersWorld = client.getWorldType().contains(WorldType.MEMBERS);
		List<ActivityDefinition> catalogue = new ArrayList<>();
		Map<AD_TASK, Boolean> observed = Map.of();
		if (filters.enables(TaskType.ACHIEVEMENT_DIARY))
		{
			catalogue.addAll(DiaryActivityCatalogue.entries());
			observed = diaryService.observeAchievementDiaries();
		}
		if (filters.enables(TaskType.SKILLING))
		{
			catalogue.addAll(SkillingActivity.entries(membersWorld, client::getSkillExperience));
		}
		if (filters.enables(TaskType.BOSS_KILL) && RuneScapeProfileType.getCurrent(client) == RuneScapeProfileType.STANDARD)
		{
			catalogue.addAll(BossActivity.entries());
			if (membersWorld)
			{
				playerService.refreshQuest(Quest.DRAGON_SLAYER_II);
			}
		}
		Map<Quest, QuestState> quests = new EnumMap<>(Quest.class);
		if (filters.enables(TaskType.QUEST) && RuneScapeProfileType.getCurrent(client) == RuneScapeProfileType.STANDARD)
		{
			catalogue.addAll(QuestActivity.entries());
			playerService.refreshQuestPoints();
			for (Quest quest : QuestActivity.questsToRead())
			{
				quests.put(quest, playerService.refreshQuest(quest));
			}
		}
		return new RollInputs(catalogue, membersWorld, observed, quests);
	}

	private Status availability(ActivityDefinition activity, RollInputs inputs)
	{
		switch (activity.getType())
		{
			case ACHIEVEMENT_DIARY:
				return DiaryActivityCatalogue.availability(activity, inputs.membersWorld, inputs.observed,
				    diaryService::isGroupCompleted);
			case QUEST:
				return QuestActivity.availability(activity, inputs.membersWorld, inputs.quests);
			case BOSS_KILL:
				if (BossActivity.availability(inputs.membersWorld) == Status.UNMET)
				{
					return Status.UNMET;
				}
				return BossKillCounters.read(activity.getId(), client::getServerVarpValue).isPresent()
				    ? Status.MET : Status.UNKNOWN;
			default:
				return Status.MET;
		}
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
	public void onVarbitChanged(VarbitChanged event)
	{
		// The starter quests all award quest points. Defer the script read until the next game tick.
		if (event.getVarpId() == VarPlayerID.QP)
		{
			questCheckPending = true;
		}
	}

	private void refreshQuestProgress()
	{
		long instance = taskSessions.activeInstance();
		boolean newInstance = observedQuestInstance != instance;
		if (newInstance)
		{
			observedQuestInstance = instance;
			activeQuest = taskSessions.current()
			    .filter(session -> session.getStatus() == TaskSession.Status.ACTIVE)
			    .flatMap(session -> QuestActivity.questForSignal(session.getTask().getCompletionSignal()))
			    .orElse(null);
		}
		if (activeQuest == null)
		{
			questCheckPending = false;
			return;
		}
		if (!newInstance && !questCheckPending && ++ticksSinceQuestCheck < QUEST_REFRESH_TICKS)
		{
			return;
		}

		questCheckPending = false;
		ticksSinceQuestCheck = 0;
		if (playerService.refreshQuest(activeQuest) == QuestState.FINISHED)
		{
			taskSessions.observeComplete(CompletionSignal.Type.QUEST_STATUS, activeQuest.name());
		}
	}

	@Subscribe
	public void onAccountHashChanged(AccountHashChanged event)
	{
		invalidateOffer();
		taskSessions.suspend();
	}

	@Subscribe
	public void onWorldChanged(WorldChanged event)
	{
		invalidateOffer();
	}

	private boolean acceptTask(RolledTask task)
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
			case BOSS_KILL_COUNT:
				OptionalInt bossBaseline = readBossCounter(signal);
				if (bossBaseline.isEmpty())
				{
					log.debug("Personal boss kill baseline unavailable for {}", signal.getTargetId());
					return false;
				}
				return taskSessions.accept(task, bossBaseline.getAsInt());
			case ELAPSED_TIME:
			case DIARY_TASK_STATUS:
			case QUEST_STATUS:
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

	private String activeTaskProfile()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			return null;
		}
		Player player = client.getLocalPlayer();
		long hash = client.getAccountHash();
		if (player == null || player.getName() == null || hash == RuneScapeProfile.ACCOUNT_HASH_INVALID)
		{
			return null;
		}
		RuneScapeProfileType profileType = RuneScapeProfileType.getCurrent(client);
		return profileType.name().toLowerCase(Locale.ROOT) + "-" + Long.toUnsignedString(hash, 16);
	}

	private boolean activateTaskProfile()
	{
		String profile = activeTaskProfile();
		if (profile == null)
		{
			if (client.getGameState() == GameState.LOGGED_IN)
			{
				taskSessions.suspend();
			}
			return false;
		}
		taskSessions.activate(profile);
		return true;
	}

	private void refreshCounterProgress(TaskSession session)
	{
		if (session.getStatus() != TaskSession.Status.ACTIVE)
		{
			return;
		}
		CompletionSignal signal = session.getTask().getCompletionSignal();
		switch (signal.getType())
		{
			case BOSS_KILL_COUNT:
				readBossCounter(signal).ifPresent(total ->
				    taskSessions.observeCounter(signal.getType(), signal.getTargetId(), total));
				break;
			case SKILL_XP_GAIN:
			case EXACT_SKILL_XP_GAIN:
				if (session.getLastCounter() == null)
				{
					Integer counter = readSkillCounter(signal);
					if (counter != null)
					{
						taskSessions.observeSkillXp(skillId(signal), counter);
					}
				}
				break;
			default:
				break;
		}
	}

	private OptionalInt readBossCounter(CompletionSignal signal)
	{
		if (!playerStateInitialized || initializePlayerState || client.getGameState() != GameState.LOGGED_IN
		    || client.getLocalPlayer() == null || !activeAccountName.equals(client.getLocalPlayer().getName())
		    || RuneScapeProfileType.getCurrent(client) != RuneScapeProfileType.STANDARD
		    || !client.getWorldType().contains(WorldType.MEMBERS))
		{
			return OptionalInt.empty();
		}
		return BossKillCounters.read(signal.getTargetId(), client::getServerVarpValue);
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

	private void rollForPanel(TaskFilters filters)
	{
		invalidateOffer();
		TaskOffer.Context context = offerContext();
		if (context == null || !canOfferTask())
		{
			return;
		}
		RollInputs inputs = readRollInputs(filters);
		if (inputs == null)
		{
			offerNotice = "Wait for your character to finish loading.";
			return;
		}
		TaskRoller.Result result = rollTask(filters, inputs);
		Optional<RolledTask> rolled = result.getTask();
		if (rolled.isPresent())
		{
			offer = new TaskOffer(++offerSequence, context, rolled.get(), filters);
			return;
		}
		switch (result.getEmptyReason().orElseThrow())
		{
			case NO_MATCHING_FILTERS:
				offerNotice = "No supported objectives match those task types and tiers.";
				break;
			case UNVERIFIED_DATA:
				offerNotice = filters.enables(TaskType.ACHIEVEMENT_DIARY) && !filters.enables(TaskType.QUEST)
				    && !filters.enables(TaskType.BOSS_KILL)
				    && inputs.membersWorld && !hasLumbridgeObservation(inputs.observed)
				    ? "Open the Lumbridge & Draynor diary and roll again."
				    : "Task requirements or completion could not be verified.";
				break;
			default:
				offerNotice = "No eligible tasks match those settings.";
				break;
		}
	}

	private static boolean hasLumbridgeObservation(Map<AD_TASK, Boolean> observed)
	{
		return observed.keySet().stream().anyMatch(task -> task instanceof AD_LUMBRIDGE_TASK);
	}

	private void acceptFromPanel(long offerId)
	{
		TaskOffer selected = offer;
		TaskOffer.Context context = offerContext();
		invalidateOffer();
		if (selected == null || !selected.matches(offerId, context) || !canOfferTask())
		{
			offerNotice = "That offer expired. Roll again when your character is ready.";
			return;
		}
		RollInputs inputs = readRollInputs(selected.getFilters());
		if (inputs == null || !taskRoller.remainsEligible(selected.getTask(), inputs.catalogue,
		    playerService.getPlayerState(), selected.getFilters(), activity -> availability(activity, inputs)))
		{
			offerNotice = selected.getTask().getType() == TaskType.ACHIEVEMENT_DIARY
			    && inputs != null && !hasLumbridgeObservation(inputs.observed)
			    ? "Open the Lumbridge & Draynor diary and roll again."
			    : "That task is no longer eligible. Roll again.";
			return;
		}
		if (!acceptTask(selected.getTask()))
		{
			offerNotice = "Could not start that task. Roll again when your character is ready.";
		}
	}

	private void cancelFromPanel(TaskPanelView.CancelIntent intent)
	{
		if (intent.matches(offerContext()) && activateTaskProfile())
		{
			taskSessions.cancel(intent.getSessionInstance());
		}
	}

	private boolean canOfferTask()
	{
		return taskSessions.availability() == TaskSessionService.Availability.READY
		    && taskSessions.current().map(session -> session.getStatus() != TaskSession.Status.ACTIVE).orElse(true);
	}

	private TaskOffer.Context offerContext()
	{
		String profile = activeTaskProfile();
		return profile == null ? null : new TaskOffer.Context(profile, client.getWorld(), offerGeneration);
	}

	private void invalidateOffer()
	{
		offer = null;
		offerNotice = "";
		offerGeneration++;
	}

	private void syncPanel(PanelBinding target)
	{
		if (lastPanel != target)
		{
			lastPanel = target;
			lastView = null;
			invalidateOffer();
		}
	}

	private void publishPanel(boolean force)
	{
		PanelBinding target = panel;
		syncPanel(target);
		if (target == null)
		{
			return;
		}
		TaskOffer.Context context = offerContext();
		if (offer != null && !offer.getContext().equals(context))
		{
			invalidateOffer();
		}
		TaskPanelView view;
		if (context == null)
		{
			view = TaskPanelView.of(null, null, false, "Log in to roll or resume a task.");
		}
		else
		{
			taskSessions.activate(context.getProfile());
			switch (taskSessions.availability())
			{
				case LOADING:
					view = TaskPanelView.of(null, null, false, "Loading your saved task…");
					break;
				case LOAD_FAILED:
					view = TaskPanelView.of(null, null, false, "Could not load your saved task. Check the RuneLite log.");
					break;
				case READY:
					TaskSession session = taskSessions.current().orElse(null);
					boolean active = session != null && session.getStatus() == TaskSession.Status.ACTIVE;
					String notice = active ? "Task in progress."
					    : !offerNotice.isEmpty() ? offerNotice
					    : offer != null ? "Accept this task or roll again."
					    : session != null ? inactiveTaskNotice(session)
					    : "Choose task types and tiers, then roll.";
					TaskPanelView.CancelIntent cancellation = active
					    ? new TaskPanelView.CancelIntent(context, taskSessions.activeInstance()) : null;
					view = TaskPanelView.of(session, active ? null : offer, !active, notice, cancellation);
					break;
				default:
					view = TaskPanelView.of(null, null, false, "Waiting for your character.");
					break;
			}
		}
		if (force || !view.equals(lastView))
		{
			lastView = view;
			long version = target.appliedCommandVersion;
			SwingUtilities.invokeLater(() -> {
				if (panel == target && target.submittedCommandVersion == version)
				{
					target.view.render(view);
				}
			});
		}
	}

	private static String inactiveTaskNotice(TaskSession session)
	{
		return session.getStatus() == TaskSession.Status.CANCELLED
		    ? "Task canceled. Roll for another." : "Task complete. Roll for another.";
	}

	private final class PanelBinding
	{
		private final GielinorSessionsPanel view = new GielinorSessionsPanel(
		    filters -> submit(() -> rollForPanel(filters)),
		    offerId -> submit(() -> acceptFromPanel(offerId)),
		    () -> submit(GielinorSessionsPlugin.this::invalidateOffer),
		    intent -> submit(() -> cancelFromPanel(intent)));
		private final NavigationButton navigation = NavigationButton.builder()
		    .id("gielinor-sessions").tooltip("Gielinor Sessions").icon(GielinorSessionsPanel.icon()).panel(view).build();
		private volatile long submittedCommandVersion;
		private long appliedCommandVersion;

		private void submit(Runnable action)
		{
			long version = ++submittedCommandVersion;
			clientThread.invokeLater(() -> {
				if (panel == this && submittedCommandVersion == version)
				{
					syncPanel(this);
					action.run();
					appliedCommandVersion = version;
					publishPanel(true);
				}
			});
		}
	}

	private static final class RollInputs
	{
		private final List<ActivityDefinition> catalogue;
		private final boolean membersWorld;
		private final Map<AD_TASK, Boolean> observed;
		private final Map<Quest, QuestState> quests;

		private RollInputs(List<ActivityDefinition> catalogue, boolean membersWorld, Map<AD_TASK, Boolean> observed,
		    Map<Quest, QuestState> quests)
		{
			this.catalogue = catalogue;
			this.membersWorld = membersWorld;
			this.observed = observed;
			this.quests = quests;
		}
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
