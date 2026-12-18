package com.gielinor_sessions.ui;

import com.gielinor_sessions.task.RolledTask;
import com.gielinor_sessions.task.TaskFilters;
import lombok.Value;

@Value
public class TaskOffer
{
	long id;
	Context context;
	RolledTask task;
	TaskFilters filters;

	public boolean matches(long acceptedId, Context activeContext)
	{
		return id == acceptedId && context.equals(activeContext);
	}

	@Value
	public static class Context
	{
		String profile;
		int world;
		long generation;
	}
}
