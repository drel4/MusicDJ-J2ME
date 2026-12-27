@echo off
setlocal
cd /d "%~dp0"
set "JDK8=C:\Program Files (x86)\Java\jdk1.8.0_152\bin"
if defined JAVA8_HOME set "JDK8=%JAVA8_HOME%\bin"
if not exist "%JDK8%\javac.exe" goto :nojdk
set "SDK=E:\Java_ME_platform_SDK_3.0"
if defined JAVA_ME_SDK set "SDK=%JAVA_ME_SDK%"
if not exist "%SDK%\lib\midp_2.0.jar" goto :nosdk
if exist build rmdir /s /q build
mkdir build\classes
mkdir build\preverified
if not exist dist mkdir dist
dir /s /b src\*.java > build\sources.txt
"%JDK8%\javac.exe" -Xlint:-options -encoding UTF-8 -source 1.3 -target 1.1 -bootclasspath "%SDK%\lib\cldc_1.1.jar;%SDK%\lib\midp_2.0.jar;%SDK%\lib\jsr135_1.1.jar;%SDK%\lib\jsr75_1.0.jar" -d build\classes @build\sources.txt
if errorlevel 1 exit /b 1
"%SDK%\bin\preverify.exe" -classpath "%SDK%\lib\cldc_1.1.jar;%SDK%\lib\midp_2.0.jar;%SDK%\lib\jsr135_1.1.jar;%SDK%\lib\jsr75_1.0.jar;build\classes" -d build\preverified build\classes
if errorlevel 1 exit /b 1
xcopy /e /i /q /y res build\preverified\res >nul
copy /y res\icon.png build\preverified\icon.png >nul
"%JDK8%\jar.exe" cfm dist\MusicDJ.jar build_manifest.txt -C build\preverified .
if errorlevel 1 exit /b 1
for %%A in ("dist\MusicDJ.jar") do set "JARSIZE=%%~zA"
echo MIDlet-Name: MusicDJ> dist\MusicDJ.jad
echo MIDlet-Vendor: MusicDJ Recreation>> dist\MusicDJ.jad
echo MIDlet-Version: 1.1.0>> dist\MusicDJ.jad
echo MIDlet-1: MusicDJ, /icon.png, com.musicdj.MusicDJMidlet>> dist\MusicDJ.jad
echo MIDlet-Jar-URL: MusicDJ.jar>> dist\MusicDJ.jad
echo MIDlet-Jar-Size: %JARSIZE%>> dist\MusicDJ.jad
echo MicroEdition-Configuration: CLDC-1.1>> dist\MusicDJ.jad
echo MicroEdition-Profile: MIDP-2.0>> dist\MusicDJ.jad
echo Built dist\MusicDJ.jar (%JARSIZE% bytes^) and dist\MusicDJ.jad
exit /b 0
:nojdk
echo JDK 8 not found at "%JDK8%"
exit /b 2
:nosdk
echo Java ME SDK not found at "%SDK%"
exit /b 2
