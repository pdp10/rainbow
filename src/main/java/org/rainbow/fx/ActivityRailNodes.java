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
package org.rainbow.fx;

import javafx.scene.control.Button;
import javafx.scene.layout.VBox;

/**
 * Result bundle returned by {@link ActivityRailBuilder} exposing the built rail container
 * and its quick-action toggle buttons.
 */
record ActivityRailNodes(VBox rail, Button policyBarButton, Button compareButton) {
}
