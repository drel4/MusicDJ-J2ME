@echo off
setlocal
cd /d "%~dp0"
set "JDK8=C:\Program Files (x86)\Java\jdk1.8.0_152\bin"
if defined JAVA8_HOME set "JDK8=%JAVA8_HOME%\bin"
if not exist "%JDK8%\javac.exe" goto :nojdk
if not exist build\preverified\com\musicdj\MidiUtil.class goto :nobuild
if not exist build\testclasses mkdir build\testclasses
"%JDK8%\javac.exe" -cp build\preverified -d build\testclasses tools\TestExport.java
if errorlevel 1 exit /b 1
"%JDK8%\java.exe" -cp "build\preverified;build\testclasses" TestExport
exit /b %errorlevel%
:nojdk
echo JDK 8 not found at "%JDK8%"
exit /b 2
:nobuild
echo Run build.bat first
exit /b 2
