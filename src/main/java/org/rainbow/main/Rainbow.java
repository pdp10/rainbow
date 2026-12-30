/*
 * Rainbow - A simulator of processes and resources in a multitasking computer.
 * Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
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
 *
 * You should have received a copy of the GNU General Public License along
 * with this program; if not, write to the Free Software Foundation, Inc.,
 * 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
 */
package org.rainbow.main;

import org.rainbow.fx.RainbowFXApp;

/**
 * Starts the Rainbow JavaFX application.
 *
 * @author Dalle Pezze Piero
 */
public class Rainbow {

	/**
	 * Utility entry-point class; use {@link #main(String[])} to launch Rainbow.
	 */
	private Rainbow() {
	}

	/**
	 * Launches the Rainbow JavaFX desktop application, or runs the headless CLI when
	 * headless flags (such as {@code --headless}, {@code --list-policies}, or
	 * {@code --batch-stdin}) are supplied.
	 *
	 * @param args optional command-line arguments
	 */
	public static void main(String[] args) {
		if (RainbowCli.shouldHandleArgs(args)) {
			int exitCode = RainbowCli.run(args, System.in, System.out, System.err);
			System.exit(exitCode);
		}
		RainbowFXApp.launchApp(args);
	}
}
