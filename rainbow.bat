@echo off
rem Rainbow - A simulator of computer processes and resources.
rem Copyright (C) 2006. E-mail: piero.dallepezze@gmail.com
rem
rem This program is free software; you can redistribute it and/or modify
rem it under the terms of the GNU General Public License as published by
rem the Free Software Foundation; either version 3 of the License, or
rem (at your option) any later version.
rem
rem This program is distributed in the hope that it will be useful,
rem but WITHOUT ANY WARRANTY; without even the implied warranty of
rem MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
rem GNU General Public License for more details.
rem
rem You should have received a copy of the GNU General Public License along
rem with this program; if not, write to the Free Software Foundation, Inc.,
rem 51 Franklin Street, Fifth Floor, Boston, MA 02110-1301 USA.

pushd "%~dp0"
if "%JAVA_OPTS%"=="" set "JAVA_OPTS=-XX:MaxRAMPercentage=50.0"
java %JAVA_OPTS% --enable-native-access=ALL-UNNAMED -jar target\rainbow-4.19.23-jar-with-dependencies.jar %*
popd