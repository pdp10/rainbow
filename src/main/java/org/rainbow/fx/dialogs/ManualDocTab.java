/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006-2026 Rainbow Team
 *
 * This program is free software; you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation; either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 */
package org.rainbow.fx.dialogs;

import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Documentation tabs available inside {@link UserManualDialog}.
 */
public enum ManualDocTab {
	/** End-user operational manual ({@code doc/user_manual/user_manual.md}). */
	USER_MANUAL("User Manual",
			Paths.get("doc", "user_manual", "user_manual.md"),
			"https://github.com/pdp10/rainbow/blob/main/doc/user_manual/user_manual.md"),
	/** Developer architecture &amp; design-patterns guide ({@code doc/developer_manual/developer_manual.md}). */
	DEVELOPER_MANUAL("Developer Guide & Architecture",
			Paths.get("doc", "developer_manual", "developer_manual.md"),
			"https://github.com/pdp10/rainbow/blob/main/doc/developer_manual/developer_manual.md"),
	/** Release changelog ({@code RELEASE_NOTES.md}). */
	RELEASE_NOTES("Release Notes",
			Paths.get("RELEASE_NOTES.md"),
			"https://github.com/pdp10/rainbow/blob/main/RELEASE_NOTES.md");

	final String label;
	final Path localPath;
	final String remoteUrl;

	ManualDocTab(String label, Path localPath, String remoteUrl) {
		this.label = label;
		this.localPath = localPath;
		this.remoteUrl = remoteUrl;
	}
}
