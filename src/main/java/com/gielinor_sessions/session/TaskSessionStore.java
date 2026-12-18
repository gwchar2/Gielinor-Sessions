package com.gielinor_sessions.session;

import java.util.function.Consumer;
import lombok.Value;

public interface TaskSessionStore
{
	@Value
	class LoadResult
	{
		// A successful load with no session means this account has no session file.
		boolean success;
		TaskSession session;
	}

	/** Calls back on the session owner's thread with a missing, loaded, or failed result. */
	void load(String profile, Consumer<LoadResult> callback);

	/** Queues an immutable checkpoint, ordered with other reads and writes. */
	void save(String profile, TaskSession session);
}
