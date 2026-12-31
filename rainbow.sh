#!/usr/bin/env bash
#
# Rainbow - A simulator of computer processes and resources.
# Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
#
# This program is free software; you can redistribute it and/or modify
# it under the terms of the GNU General Public License as published by
# the Free Software Foundation; either version 3 of the License, or
# (at your option) any later version.
#
# This program is distributed in the hope that it will be useful,
# but WITHOUT ANY WARRANTY; without even the implied warranty of
# MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
# GNU General Public License for more details.
#
# You should have received a copy of the GNU General Public License along
# with this program; if not, write to the Free Software Foundation, Inc.,
# 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.
#

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR" || exit 1

read -r -a java_opts <<< "${JAVA_OPTS:--XX:MaxRAMPercentage=50.0}"
exec java "${java_opts[@]}" --enable-native-access=ALL-UNNAMED -jar target/rainbow-5.0.4-jar-with-dependencies.jar "$@"
