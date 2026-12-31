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
package org.rainbow.language;

/**
 * Immutable descriptor representing a supported Rainbow UI locale entry.
 */
public final class LanguageItem {

	private final String name;
	private final String iconID;
	private final String fileName;
	private final String languageNamesKey;

	LanguageItem(String name, String iconID, String fileName, String languageNamesKey) {
		this.name = name;
		this.iconID = iconID;
		this.fileName = fileName;
		this.languageNamesKey = languageNamesKey;
	}

	/**
	 * Returns the English identifier name of this language entry.
	 *
	 * @return canonical language name
	 */
	public String getName() {
		return name;
	}

	/**
	 * Returns the flag icon resource identifier associated with this language.
	 *
	 * @return flag icon code (for example {@code "gb"} or {@code "it"})
	 */
	public String getIconID() {
		return iconID;
	}

	/**
	 * Returns the YAML translation filename under {@code language/}.
	 *
	 * @return translation YAML filename
	 */
	public String getFileName() {
		return fileName;
	}

	/**
	 * Returns the localized native language display name if available.
	 *
	 * @return native language display name, falling back to {@link #getName()}
	 */
	public String getDisplayName() {
		String nativeName = Language.resolveNativeName(languageNamesKey);
		return (nativeName != null && !nativeName.isEmpty()) ? nativeName : name;
	}
}
