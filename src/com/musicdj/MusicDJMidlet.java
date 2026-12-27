package com.musicdj;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Timer;
import java.util.TimerTask;
import javax.microedition.lcdui.Alert;
import javax.microedition.lcdui.AlertType;
import javax.microedition.lcdui.Choice;
import javax.microedition.lcdui.ChoiceGroup;
import javax.microedition.lcdui.Command;
import javax.microedition.lcdui.CommandListener;
import javax.microedition.lcdui.Display;
import javax.microedition.lcdui.Displayable;
import javax.microedition.lcdui.Form;
import javax.microedition.lcdui.Gauge;
import javax.microedition.lcdui.Item;
import javax.microedition.lcdui.ItemStateListener;
import javax.microedition.lcdui.List;
import javax.microedition.lcdui.StringItem;
import javax.microedition.lcdui.TextField;
import javax.microedition.midlet.MIDlet;

/**
 * MusicDJ for MIDP 2.0 / CLDC 1.1.
 *
 * Localized (English / Russian) MIDlet. Playback always uses plain MIDI (no SEM1 chunk);
 * Save Song writes full MusicDJ-compatible MIDI with SEM1 (unless the plain MIDI checkbox is set).
 */
public class MusicDJMidlet extends MIDlet implements CommandListener, ItemStateListener {
    private static final int OPT_PLAY = 0;
    private static final int OPT_TEMPO = 1;
    private static final int OPT_BARS = 2;
    private static final int OPT_BLOCKS = 3;
    private static final int OPT_LOOP = 4;
    private static final int OPT_SAVE = 5;
    private static final int OPT_LOAD = 6;
    private static final int OPT_NEW = 7;
    private static final int OPT_DEMO = 8;
    private static final int OPT_SETTINGS = 9;
    private static final int OPT_HELP = 10;
    private static final int OPT_EXIT = 11;

    private Display display;
    private boolean initialized = false;

    private LoopBank[] banks = new LoopBank[4];
    private boolean banksOk = false;
    private Song song = new Song();

    private MainCanvas mainCanvas;
    private PickerCanvas pickerCanvas;
    private ActionMenuCanvas actionMenuCanvas;
    private Form tempoForm;
    private Gauge tempoGauge;
    private List optionsList;
    private Form helpForm;
    private Form settingsForm;
    private ChoiceGroup startGroup;
    private ChoiceGroup langGroup;
    private ChoiceGroup swapGroup;
    private Gauge volumeGauge;
    private Form exitConfirmForm;
    private AppSettings settings = new AppSettings();

    private FileBrowserCanvas fileBrowserCanvas;
    private Form fileNameForm;
    private TextField fileNameField;
    private StringItem fileNameExtItem;
    private StringItem fileNameHintItem;
    private ChoiceGroup plainMidiGroup;

    private Command cmdBlock;
    private Command cmdPlay;
    private Command cmdStop;
    private Command cmdMore;
    private Command cmdInsert;
    private Command cmdBack;
    private Command cmdOk;
    private Command cmdSave;
    private Command cmdSelect;
    private Command cmdCancel;
    private Command cmdExitYes;

    private int clipValue = 0;
    private boolean clipHas = false;
    private int[] barClip = new int[4];
    private boolean barClipHas = false;
    private int[] savedSongState = null;
    private boolean loopMode = false;

    // file browser save state
    private Exporter fileExporter = null;
    private String pendingSaveDir = null;
    private String lastSaveBase = "";

    // audio
    private PlayerApi player = null;
    private boolean soundWarned = false;
    private boolean playing = false;
    private boolean previewMode = false;
    private boolean playLoop = false;
    private int previewCol = -1;
    private int playCol = -1;
    private int playColOffset = 0;
    private int playBpm = 80;
    private int playTotalTicks = 0;
    private long playStartMs = 0;
    private long playTotalMs = 1;
    private byte[] playMidiBytes = null;

    private Timer timer;
    private boolean timerStarted = false;

    private final Runnable tickRunnable = new Runnable() {
        public void run() {
            tickPlayback();
        }
    };

    // ---------------------------------------------------------------- lifecycle
    protected void startApp() {
        if (!initialized) {
            initialized = true;
            init();
        }
    }

    protected void pauseApp() {
        stopPlaybackInternal();
        autoSave();
    }

    protected void destroyApp(boolean unconditional) {
        stopPlaybackInternal();
        autoSave();
        if (timer != null) {
            timer.cancel();
            timer = null;
            timerStarted = false;
        }
        notifyDestroyed();
    }

    private void init() {
        display = Display.getDisplay(this);
        UIDraw.loadIcons();
        settings = AppSettings.load();
        L.language = settings.language;

        createCommands();
        loadBanks();
        try {
            player = PlayerFactory.create();
        } catch (Throwable t) {
            player = null;
        }

        mainCanvas = new MainCanvas(this);
        mainCanvas.setCommandListener(this);

        pickerCanvas = new PickerCanvas(this);
        pickerCanvas.addCommand(cmdInsert);
        pickerCanvas.addCommand(cmdBack);
        pickerCanvas.setCommandListener(this);

        buildForms();
        updateMainCommands();

        // Loop is Menu -> Loop only (not part of Settings); default OFF, remembered in RMS MusicDJLoop
        loopMode = ProjectStore.loadLoopPref();

        // "Start with" setting: Last session / Demo song / New song
        boolean[] lp = new boolean[1];
        Song tmp = new Song();
        if (settings.startWith == AppSettings.START_DEMO_SONG) {
            loadDemoToSong();
            mainCanvas.setStatus(L.t("Demo loaded", "Демо загружено"));
        } else if (settings.startWith == AppSettings.START_NEW_SONG) {
            song.reset(15);
            song.bpm = 80;
            mainCanvas.setStatus(L.t("New song", "Новая песня"));
        } else if (ProjectStore.load(ProjectStore.SLOT_AUTOSAVE, tmp, lp)) {
            song.copyFrom(tmp);
            mainCanvas.setStatus(L.t("Session restored", "Сессия восстановлена"));
        } else {
            loadDemoToSong();
            mainCanvas.setStatus(L.t("Demo loaded", "Демо загружено"));
        }
        markSongSaved();
        mainCanvas.onSongChanged();
        display.setCurrent(mainCanvas);
    }

    // ---------------------------------------------------------------- localized UI setup
    private void createCommands() {
        cmdBlock = new Command(L.t("Select", "Выбрать"), Command.SCREEN, 1);
        cmdPlay = new Command(L.t("Play", "Играть"), Command.SCREEN, 1);
        cmdStop = new Command(L.t("Stop", "Стоп"), Command.SCREEN, 1);
        cmdMore = new Command(L.t("Menu", "Меню"), Command.SCREEN, 2);
        cmdInsert = new Command(L.t("Insert", "Вставить"), Command.OK, 1);
        cmdBack = new Command(L.t("Back", "Назад"), Command.BACK, 1);
        cmdOk = new Command(L.t("OK", "OK"), Command.OK, 1);
        cmdSave = new Command(L.t("Save", "Сохранить"), Command.OK, 1);
        cmdSelect = new Command(L.t("Select", "Выбрать"), Command.OK, 1);
        cmdCancel = new Command(L.t("Cancel", "Отмена"), Command.BACK, 1);
        cmdExitYes = new Command(L.t("Exit", "Выход"), Command.OK, 1);
    }

    private void removeCommands(Displayable d, Command[] cmds) {
        if (d == null) return;
        for (int i = 0; i < cmds.length; i++) {
            if (cmds[i] != null) {
                try {
                    d.removeCommand(cmds[i]);
                } catch (Throwable t) {
                }
            }
        }
    }

    private String tempoLabel() {
        return L.isRu() ? ("Темп: " + song.bpm + " BPM") : ("BPM: " + song.bpm);
    }

    private String volumeLabel() {
        return L.t("Volume: ", "Громкость: ") + settings.volumeLevel + "/" + AppSettings.VOLUME_LEVELS;
    }

    private void buildForms() {
        // tempo form
        tempoForm = new Form(L.t("Tempo", "Темп"));
        int gval = UIDraw.clamp(song.bpm - 50, 0, 150);
        tempoGauge = new Gauge(tempoLabel(), true, 150, gval);
        tempoForm.append(tempoGauge);
        tempoForm.append(new StringItem("", L.t("Range: 50 - 200 BPM", "Диапазон: 50–200 BPM")));
        tempoForm.addCommand(cmdOk);
        tempoForm.addCommand(cmdBack);
        tempoForm.setCommandListener(this);
        tempoForm.setItemStateListener(this);

        // file-name entry form for Save Song (.mid fixed)
        fileNameForm = new Form(L.t("Save Song", "Сохранить песню"));
        fileNameField = new TextField(L.t("File name", "Имя файла"), "MusicDJ", 48, TextField.ANY);
        fileNameExtItem = new StringItem(L.t("Extension", "Расширение"), L.t(".mid (fixed)", ".mid (фикс.)"));
        fileNameHintItem = new StringItem(L.t("Folder", "Папка"), "");
        fileNameForm.append(fileNameField);
        fileNameForm.append(fileNameExtItem);
        fileNameForm.append(fileNameHintItem);
        plainMidiGroup = new ChoiceGroup(L.t("Save options", "Параметры сохранения"), Choice.MULTIPLE);
        plainMidiGroup.append(L.t("Save plain MIDI (Won't open in MusicDJ later!!!)",
                "Сохранить простой MIDI (не откроется в MusicDJ!!!)"), null);
        fileNameForm.append(plainMidiGroup);
        fileNameForm.addCommand(cmdSave);
        fileNameForm.addCommand(cmdCancel);
        fileNameForm.setCommandListener(this);

        // help form
        helpForm = new Form(L.t("Help", "Справка"));
        String helpText;
        if (L.isRu()) {
            helpText =
                    "MusicDJ для J2ME (MIDP 2.0).\n\n" +
                    "ГЛАВНЫЙ ЭКРАН\n" +
                    "По умолчанию: левый софткей Select (выбор для ячейки),\n" +
                    "центр / OK / 5: Play / Stop.\n" +
                    "Настройка «Поменять местами Select и Play» меняет ТОЛЬКО Select и Play\n" +
                    "на главном экране (левый софткей = Play/Stop, центр = Select).\n" +
                    "Во время проигрывания левый софткей всегда Stop (настройка не действует),\n" +
                    "центр тоже останавливает воспроизведение.\n" +
                    "Правый софткей: Menu.\n" +
                    "Стрелки: перемещение; на краях переход на другую сторону.\n" +
                    "# : меню Bars..., * : меню Cells....\n" +
                    "На маленьких экранах показывается одна дорожка; Up/Down переключает её.\n" +
                    "Двойной тап по ячейке: открыть пикер.\n\n" +
                    "МЕНЮ BARS (#) — цифры 1–7 (или Select) запускают сразу:\n" +
                    "1 Удалить: Select удаляет выбранный такт сразу (можно несколько); Back — выход.\n" +
                    "2 Добавить: Left/Right меняет число тактов, OK применяет.\n" +
                    "3 Дублировать: выбрать такт, Select -> стрелка до/после; Left/Right, OK дублирует\n" +
                    "(можно несколько); Back — выход.\n" +
                    "4 Копировать такт: выбрать такт, Select копирует 4 дорожки.\n" +
                    "5 Вставить такт: выбрать такт, Select, Left/Right до/сюда/после, OK вставляет\n" +
                    "(можно несколько); Back — выход.\n" +
                    "6 Играть такт: играет только выбранный такт.\n" +
                    "7 Играть с такта: играет с выбранного такта до конца (цикл, если Loop On).\n\n" +
                    "МЕНЮ CELLS (*) — цифры 1–3 (или Select) запускают сразу:\n" +
                    "1 Копировать: выбрать ячейку, Select копирует.\n" +
                    "2 Вставить: мульти-вставка: тап или Select сразу вставляет в ячейку;\n" +
                    "правый софткей Back выходит из режима.\n" +
                    "3 Очистить: тап или Select сразу очищает ячейки (можно несколько); Back — выход.\n" +
                    "В режимах цифр нет: Select/OK, Cancel/Back или центр; Back завершает мульти-режим.\n\n" +
                    "СОХРАНЕНИЕ / ЗАГРУЗКА (JSR-75)\n" +
                    "Сохранить песню...: Select открывает папки; выберите «Сохранить здесь»\n" +
                    "(Select), введите имя (.mid фикс.), затем Save. Пишется MIDI с SEM1 —\n" +
                    "формат оригинального MusicDJ.\n" +
                    "Галочка «Сохранить простой MIDI (не откроется в MusicDJ!!!)» убирает SEM1.\n" +
                    "Загрузить песню...: Select открывает папки и загружает .mid/.mdj.\n" +
                    "Загрузка .mdj сохранена; сохранение .mdj убрано.\n\n" +
                    "НАСТРОЙКИ\n" +
                    "Запуск: Прошлая сессия / Демо-песня / Новая песня.\n" +
                    "Язык: English / Русский.\n" +
                    "Громкость: 10 уровней (слайдер).\n" +
                    "Поменять местами Select и Play: Выкл / Вкл (только главный экран).\n" +
                    "Проигрывание всегда использует Plain MIDI (без SEM1); сохранение — с SEM1.\n\n" +
                    "МЕНЮ\n" +
                    "Play/Stop, Темп, Bars..., Cells..., Loop, Сохранить песню..., Загрузить песню...,\n" +
                    "Новая песня, Загрузить демо, Настройки..., Справка, Выход.";
        } else {
            helpText =
                    "MusicDJ for J2ME (MIDP 2.0).\n\n" +
                    "MAIN SCREEN\n" +
                    "Default: left softkey Select (choose for the selected cell),\n" +
                    "center / OK / 5: Play / Stop.\n" +
                    "Settings -> 'Swap play and select actions' swaps ONLY Select and Play\n" +
                    "on the main screen (left softkey = Play/Stop, center = Select).\n" +
                    "During playback the left softkey is always Stop (ignores that setting)\n" +
                    "and the center key also stops playback.\n" +
                    "Right softkey: Menu.\n" +
                    "Arrows: move; edges wrap around (Left at first bar -> last).\n" +
                    "# : Bars... menu.  * : Cells... menu.\n" +
                    "Very small screens show one instrument line; Up/Down switches row.\n" +
                    "Double-tap selected cell: open picker (touch).\n\n" +
                    "BARS MENU (#) - press 1-7 (or Select) to open at once:\n" +
                    "1 Remove: Select deletes the chosen bar immediately (repeat for more); Back exits.\n" +
                    "2 Add: Left/Right chooses total bars count, OK applies.\n" +
                    "3 Duplicate: choose bar, Select -> arrow before/after; Left/Right, OK duplicates\n" +
                    "(repeat for more); Back exits.\n" +
                    "4 Copy Bar: choose bar, Select copies its 4 tracks.\n" +
                    "5 Paste Bar: choose target bar, Select, Left/Right cycles Before/Here/After,\n" +
                    "OK inserts before/after or replaces the selected bar (repeat for more); Back exits.\n" +
                    "6 Play This Bar: play only the selected bar.\n" +
                    "7 Play From This Bar: play from selected bar to the end (loops if Loop On).\n\n" +
                    "CELLS MENU (*) - press 1/2/3 (or Select) to open at once:\n" +
                    "1 Copy: choose a cell, Select copies it (single selection).\n" +
                    "2 Paste: multi-paste: tap or Select cells to paste immediately; right\n" +
                    "softkey Back just exits paste mode (changes are already applied).\n" +
                    "3 Clear: tap or Select clears cells immediately (repeat for more); Back exits.\n" +
                    "In edit modes no digit shortcuts: Select/OK, Cancel/Back softkeys or center; Back finishes multi modes.\n\n" +
                    "SAVE / LOAD (JSR-75 file browser)\n" +
                    "Save Song...: Select opens folders; choose 'Save here' (Select) to\n" +
                    "enter file name (.mid fixed), then Save. MIDI with SEM1 chunk is\n" +
                    "written - the format the original phone MusicDJ loads.\n" +
                    "Checkbox 'Save plain MIDI (Won't open in MusicDJ later!!!)' strips SEM1.\n" +
                    "Load Song...: Select opens folders and loads the chosen .mid/.mdj file.\n" +
                    "Loading .mdj is kept for compatibility; saving .mdj was removed.\n\n" +
                    "SETTINGS\n" +
                    "Start with: Last session / Demo song / New song.\n" +
                    "Language: English / Русский.\n" +
                    "Volume: 10 levels (slider).\n" +
                    "Swap play and select actions: Off / On (main screen only).\n" +
                    "Playback always uses plain MIDI (no SEM1); Save Song writes SEM1 MIDI.\n\n" +
                    "MENU\n" +
                    "Play/Stop, Tempo, Bars..., Cells..., Loop, Save Song..., " +
                    "Load Song..., New Song, Load Demo, Settings..., Help, Exit.";
        }
        helpForm.append(new StringItem("", helpText));
        helpForm.addCommand(cmdOk);
        helpForm.addCommand(cmdBack);
        helpForm.setCommandListener(this);

        // settings form (no descriptions under options)
        settingsForm = new Form(L.t("Settings", "Настройки"));
        startGroup = new ChoiceGroup(L.t("Start with", "Запуск"), Choice.EXCLUSIVE);
        startGroup.append(L.t("Last session", "Прошлая сессия"), null);
        startGroup.append(L.t("Demo song", "Демо-песня"), null);
        startGroup.append(L.t("New song", "Новая песня"), null);
        startGroup.setSelectedIndex(UIDraw.clamp(settings.startWith, 0, AppSettings.START_NEW_SONG), true);
        settingsForm.append(startGroup);

        langGroup = new ChoiceGroup(L.t("Language", "Язык"), Choice.EXCLUSIVE);
        langGroup.append("English", null);
        langGroup.append("Русский", null);
        langGroup.setSelectedIndex(settings.language == L.RUSSIAN ? 1 : 0, true);
        settingsForm.append(langGroup);

        volumeGauge = new Gauge(volumeLabel(), true, AppSettings.VOLUME_LEVELS - 1,
                UIDraw.clamp(settings.volumeLevel - 1, 0, AppSettings.VOLUME_LEVELS - 1));
        settingsForm.append(volumeGauge);

        swapGroup = new ChoiceGroup(L.t("Swap play and select actions", "Поменять местами Select и Play"), Choice.EXCLUSIVE);
        swapGroup.append(L.t("Off", "Выкл"), null);
        swapGroup.append(L.t("On", "Вкл"), null);
        swapGroup.setSelectedIndex(settings.swapPlaySelect ? 1 : 0, true);
        settingsForm.append(swapGroup);

        settingsForm.addCommand(cmdOk);
        settingsForm.addCommand(cmdBack);
        settingsForm.setCommandListener(this);
        settingsForm.setItemStateListener(this);

        exitConfirmForm = new Form(L.t("Exit", "Выход"));
        exitConfirmForm.append(new StringItem("", L.t("Exit MusicDJ?\nThe project is not saved.",
                "Выйти из MusicDJ?\nПроект не сохранён.")));
        exitConfirmForm.addCommand(cmdExitYes);
        exitConfirmForm.addCommand(cmdCancel);
        exitConfirmForm.setCommandListener(this);
    }

    private void rebuildForLanguage() {
        Command[] old = new Command[]{cmdBlock, cmdPlay, cmdStop, cmdMore, cmdInsert, cmdBack,
                cmdOk, cmdSave, cmdSelect, cmdCancel, cmdExitYes};
        removeCommands(mainCanvas, old);
        removeCommands(pickerCanvas, old);
        removeCommands(actionMenuCanvas, old);
        removeCommands(fileBrowserCanvas, old);
        createCommands();
        pickerCanvas.addCommand(cmdInsert);
        pickerCanvas.addCommand(cmdBack);
        buildForms();
        updateMainCommands();
        mainCanvas.repaint();
    }

    // ---------------------------------------------------------------- commands / modes
    private void updateMainCommands() {
        if (mainCanvas == null) return;
        mainCanvas.removeCommand(cmdBlock);
        mainCanvas.removeCommand(cmdPlay);
        mainCanvas.removeCommand(cmdStop);
        mainCanvas.removeCommand(cmdMore);
        mainCanvas.removeCommand(cmdSelect);
        mainCanvas.removeCommand(cmdOk);
        mainCanvas.removeCommand(cmdCancel);
        mainCanvas.removeCommand(cmdBack);
        int mode = mainCanvas.getMode();
        if (mode == MainCanvas.MODE_NORMAL) {
            if (playing) {
                // During playback the left softkey is always Stop (does not obey Swap setting)
                mainCanvas.addCommand(cmdStop);
            } else if (settings.swapPlaySelect) {
                mainCanvas.addCommand(cmdPlay);
            } else {
                mainCanvas.addCommand(cmdBlock);
            }
            mainCanvas.addCommand(cmdMore);
        } else {
            if (mode == MainCanvas.MODE_ADD_BARS || mode == MainCanvas.MODE_DUPLICATE_SIDE ||
                    mode == MainCanvas.MODE_PASTE_BAR_SIDE) {
                mainCanvas.addCommand(cmdOk);
            } else {
                mainCanvas.addCommand(cmdSelect);
            }
            if (mainCanvas.isBackToFinishMode()) {
                mainCanvas.addCommand(cmdBack);
            } else {
                mainCanvas.addCommand(cmdCancel);
            }
        }
        mainCanvas.repaint();
    }

    public void onEditModeChanged() {
        updateMainCommands();
    }

    public void mainEditPrimary() {
        if (mainCanvas == null) return;
        mainCanvas.primaryAction();
        updateMainCommands();
        mainCanvas.repaint();
    }

    public void mainEditCancel() {
        if (mainCanvas == null) return;
        if (mainCanvas.getMode() == MainCanvas.MODE_NORMAL) return;
        mainCanvas.cancelEditMode();
        updateMainCommands();
        mainCanvas.setStatus(L.t("Cancelled", "Отменено"));
    }

    public void mainEditFinish() {
        if (mainCanvas == null) return;
        if (mainCanvas.isBackToFinishMode()) {
            mainCanvas.cancelEditMode();
            updateMainCommands();
            mainCanvas.setStatus(L.t("Done", "Готово"));
        } else {
            mainEditCancel();
        }
    }

    public boolean isSwapPlaySelect() {
        return settings.swapPlaySelect;
    }

    public void setClipboardValue(int v) {
        clipValue = v;
        clipHas = true;
    }

    public void setBarClipboard(int[] vals) {
        if (vals == null || vals.length < 4) return;
        for (int r = 0; r < 4; r++) barClip[r] = vals[r];
        barClipHas = true;
    }

    public int getBarClip(int r) {
        if (r < 0 || r >= 4) return 0;
        return barClip[r];
    }

    public void openBarsMenu() {
        openActionMenu(ActionMenuCanvas.MENU_BARS);
    }

    public void openBlocksMenu() {
        openActionMenu(ActionMenuCanvas.MENU_BLOCKS);
    }

    private void openActionMenu(int kind) {
        if (actionMenuCanvas == null) {
            actionMenuCanvas = new ActionMenuCanvas(this);
            actionMenuCanvas.setCommandListener(this);
        }
        String title = (kind == ActionMenuCanvas.MENU_BARS) ? L.t("Bars", "Такты") : L.t("Cells", "Ячейки");
        String[] items = (kind == ActionMenuCanvas.MENU_BARS)
                ? new String[]{L.t("Remove", "Удалить"), L.t("Add", "Добавить"), L.t("Duplicate", "Дублировать"),
                               L.t("Copy Bar", "Копировать такт"), L.t("Paste Bar", "Вставить такт"),
                               L.t("Play This Bar", "Играть такт"), L.t("Play From This Bar", "Играть с такта")}
                : new String[]{L.t("Copy", "Копировать"), L.t("Paste", "Вставить"), L.t("Clear", "Очистить")};
        actionMenuCanvas.open(title, items, kind);
        actionMenuCanvas.removeCommand(cmdSelect);
        actionMenuCanvas.removeCommand(cmdCancel);
        actionMenuCanvas.addCommand(cmdSelect);
        actionMenuCanvas.addCommand(cmdCancel);
        display.setCurrent(actionMenuCanvas);
    }

    public void actionMenuChoose(int idx) {
        if (actionMenuCanvas == null) return;
        if (idx < 0) {
            display.setCurrent(mainCanvas);
            updateMainCommands();
            mainCanvas.onSongChanged();
            mainCanvas.setStatus(L.t("Cancelled", "Отменено"));
            return;
        }
        int kind = actionMenuCanvas.getKind();
        if (kind == ActionMenuCanvas.MENU_BARS) {
            if (idx == 0) {
                startEditMode(MainCanvas.MODE_REMOVE_BAR);
            } else if (idx == 1) {
                startEditMode(MainCanvas.MODE_ADD_BARS);
            } else if (idx == 2) {
                startEditMode(MainCanvas.MODE_DUPLICATE_SELECT);
            } else if (idx == 3) {
                startEditMode(MainCanvas.MODE_COPY_BAR);
            } else if (idx == 4) {
                if (!barClipHas) {
                    display.setCurrent(mainCanvas);
                    updateMainCommands();
                    mainCanvas.onSongChanged();
                    mainCanvas.setStatus(L.t("Bar clipboard is empty", "Буфер тактов пуст"));
                    return;
                }
                startEditMode(MainCanvas.MODE_PASTE_BAR_SELECT);
            } else if (idx == 5) {
                stopPlaybackInternal();
                display.setCurrent(mainCanvas);
                updateMainCommands();
                mainCanvas.onSongChanged();
                playBar(mainCanvas.getCursorCol());
            } else if (idx == 6) {
                stopPlaybackInternal();
                display.setCurrent(mainCanvas);
                updateMainCommands();
                mainCanvas.onSongChanged();
                playFromBar(mainCanvas.getCursorCol());
            }
        } else {
            if (idx == 0) {
                startEditMode(MainCanvas.MODE_COPY_BLOCK);
            } else if (idx == 1) {
                if (!clipHas) {
                    display.setCurrent(mainCanvas);
                    updateMainCommands();
                    mainCanvas.onSongChanged();
                    mainCanvas.setStatus(L.t("Cell clipboard is empty", "Буфер ячеек пуст"));
                    return;
                }
                startEditMode(MainCanvas.MODE_PASTE_BLOCK);
            } else if (idx == 2) {
                startEditMode(MainCanvas.MODE_CLEAR_BLOCK);
            }
        }
    }

    private void startEditMode(int mode) {
        stopPlaybackInternal();
        mainCanvas.enterEditMode(mode, clipValue);
        display.setCurrent(mainCanvas);
        updateMainCommands();
        mainCanvas.repaint();
    }

    // ---------------------------------------------------------------- resources
    private byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[1024];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        return bo.toByteArray();
    }

    private byte[] readResource(String name) {
        InputStream in = null;
        try {
            in = getClass().getResourceAsStream(name);
        } catch (Throwable t) {
            in = null;
        }
        if (in == null && name.startsWith("/")) {
            try {
                in = getClass().getResourceAsStream(name.substring(1));
            } catch (Throwable t) {
                in = null;
            }
        }
        if (in == null) return null;
        try {
            byte[] d = readAll(in);
            in.close();
            return d;
        } catch (Throwable t) {
            try {
                in.close();
            } catch (Throwable t2) {
            }
            return null;
        }
    }

    private void loadBanks() {
        String[] names = {"DRUMS.MID", "BASS.MID", "COMP.MID", "ACC.MID"};
        banksOk = true;
        for (int i = 0; i < 4; i++) {
            banks[i] = new LoopBank();
            byte[] data = readResource("/res/" + names[i]);
            if (data == null || !banks[i].load(data)) {
                banksOk = false;
            }
        }
    }

    private void loadDemoToSong() {
        byte[] demo = readResource("/res/MusicDJ Demo.mid");
        boolean ok = false;
        if (demo != null) {
            MidiUtil.Parsed pm = MidiUtil.parse(demo);
            if (pm != null && pm.sem1 != null) {
                Song tmp = new Song();
                int cols = MidiUtil.loadSem1Into(tmp, pm.sem1);
                if (cols > 0) {
                    int bpm = MidiUtil.tempoFromParsed(pm);
                    song.copyFrom(tmp);
                    song.bpm = bpm;
                    ok = true;
                }
            }
        }
        if (!ok) {
            int[][] d = {
                {4, 11, 11, 11, 11, 11, 11, 19, 20, 27, 28},
                {0, 0, 0, 11, 12, 11, 12, 19, 20, 27, 28},
                {0, 0, 0, 0, 0, 11, 12, 19, 20, 27, 28},
                {0, 3, 0, 3, 0, 0, 0, 19, 20, 27, 28}
            };
            song.reset(15);
            song.bpm = 90;
            for (int r = 0; r < 4; r++) {
                for (int c = 0; c < d[r].length; c++) song.tile[r][c] = d[r][c];
            }
        }
    }

    private void autoSave() {
        ProjectStore.save(ProjectStore.SLOT_AUTOSAVE, song, loopMode);
    }

    // ---------------------------------------------------------------- canvas callbacks
    public Song getSong() {
        return song;
    }

    public LoopBank[] getBanks() {
        return banks;
    }

    public boolean isPlaying() {
        return playing;
    }

    public void openPicker(int row, int col) {
        if (row < 0 || row > 3 || col < 0 || col >= song.cols) return;
        stopPlaybackInternal();
        int existing = song.tile[row][col];
        pickerCanvas.open(row, col, existing);
        display.setCurrent(pickerCanvas);
    }

    public void insertPickedBlock(int inst, int col, int blockId) {
        stopPlaybackInternal();
        if (inst < 0 || inst > 3 || col < 0 || col >= song.cols) return;
        song.tile[inst][col] = blockId;
        display.setCurrent(mainCanvas);
        mainCanvas.setCursor(inst, col);
        mainCanvas.onSongChanged();
        mainCanvas.setStatus(L.t(L.instName(inst) + " bar " + (col + 1) + " = cell " + blockId,
                L.instName(inst) + " такт " + (col + 1) + " = ячейка " + blockId));
    }

    public void clearCellAndReturn(int inst, int col) {
        stopPlaybackInternal();
        if (inst < 0 || inst > 3 || col < 0 || col >= song.cols) return;
        song.tile[inst][col] = 0;
        display.setCurrent(mainCanvas);
        mainCanvas.setCursor(inst, col);
        mainCanvas.onSongChanged();
        mainCanvas.setStatus(L.t(L.instName(inst) + " bar " + (col + 1) + " cleared",
                L.instName(inst) + " такт " + (col + 1) + " очищен"));
    }

    /** Playback is always plain MIDI (no SEM1); Save Song always writes full SEM1 MIDI. */
    private byte[] buildPlaybackMidi(Song s) {
        return MidiUtil.buildSongMidi(s, banks, false);
    }

    public void previewBlock(int inst, int blockId) {
        if (!banksOk || blockId < 1 || blockId > 32) return;
        Song one = new Song();
        one.reset(1);
        one.bpm = song.bpm;
        one.tile[inst][0] = blockId;
        byte[] midi = buildPlaybackMidi(one);
        if (midi == null) return;
        startPlayback(midi, song.bpm, MidiUtil.TICKS_PER_BAR, false, true, -1, false, 0);
    }

    private void playBar(int col) {
        if (!banksOk || col < 0 || col >= song.cols) return;
        Song one = new Song();
        one.reset(1);
        one.bpm = song.bpm;
        boolean any = false;
        for (int r = 0; r < 4; r++) {
            one.tile[r][0] = song.tile[r][col];
            if (one.tile[r][0] != 0) any = true;
        }
        if (!any) {
            mainCanvas.setStatus(L.t("This bar is empty", "Этот такт пуст"));
            return;
        }
        byte[] midi = buildPlaybackMidi(one);
        if (midi == null) return;
        if (!startPlayback(midi, song.bpm, MidiUtil.TICKS_PER_BAR, false, true, col, true, 0)) {
            mainCanvas.setStatus(L.t("MIDI audio unavailable", "MIDI-аудио недоступно"));
        }
    }

    private void playFromBar(int startCol) {
        if (!banksOk) {
            showAlert("MusicDJ", L.t("Loop banks (DRUMS/BASS/COMP/ACC) could not be loaded.",
                    "Не удалось загрузить банки лупов (DRUMS/BASS/COMP/ACC)."), AlertType.ERROR, null);
            return;
        }
        int total = song.trimmedLength();
        if (total <= 0) {
            mainCanvas.setStatus(L.t("Song is empty", "Песня пуста"));
            return;
        }
        if (startCol < 0) startCol = 0;
        if (startCol >= song.cols) return;
        if (startCol >= total) {
            mainCanvas.setStatus(L.t("Nothing to play from this bar", "С этого такта нечего играть"));
            return;
        }
        int subCols = total - startCol;
        Song sub = new Song();
        sub.reset(subCols);
        sub.bpm = song.bpm;
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < subCols; c++) {
                sub.tile[r][c] = song.tile[r][startCol + c];
            }
        }
        byte[] midi = buildPlaybackMidi(sub);
        if (midi == null) {
            mainCanvas.setStatus(L.t("Cannot build MIDI", "Не удалось собрать MIDI"));
            return;
        }
        if (!startPlayback(midi, song.bpm, subCols * MidiUtil.TICKS_PER_BAR, loopMode, false, -1, true, startCol)) {
            mainCanvas.setStatus(L.t("MIDI playback is not supported here", "Проигрывание MIDI недоступно"));
            showAlert(L.t("Audio", "Аудио"), L.t("MIDI playback (MMAPI audio/midi) is not available on this device/emulator. " +
                    "Editing and MIDI export still work.", "Проигрывание MIDI (MMAPI audio/midi) недоступно на этом устройстве/эмуляторе. " +
                    "Редактирование и сохранение MIDI работают."), AlertType.WARNING, null);
        }
    }

    // ---------------------------------------------------------------- playback
    public void togglePlayStop() {
        if (playing) {
            finishPlayback();
            mainCanvas.setStatus(L.t("Stopped", "Остановлено"));
            return;
        }
        if (mainCanvas != null && mainCanvas.getMode() != MainCanvas.MODE_NORMAL) {
            return;
        }
        if (!banksOk) {
            showAlert("MusicDJ", L.t("Loop banks (DRUMS/BASS/COMP/ACC) could not be loaded.",
                    "Не удалось загрузить банки лупов (DRUMS/BASS/COMP/ACC)."), AlertType.ERROR, null);
            return;
        }
        int len = song.trimmedLength();
        if (len <= 0) {
            mainCanvas.setStatus(L.t("Song is empty - insert cells first", "Песня пуста — сначала вставьте ячейки"));
            return;
        }
        byte[] midi = buildPlaybackMidi(song);
        if (midi == null) {
            mainCanvas.setStatus(L.t("Cannot build MIDI", "Не удалось собрать MIDI"));
            return;
        }
        if (!startPlayback(midi, song.bpm, len * MidiUtil.TICKS_PER_BAR, loopMode, false, -1, true, 0)) {
            mainCanvas.setStatus(L.t("MIDI playback is not supported here", "Проигрывание MIDI недоступно"));
            showAlert(L.t("Audio", "Аудио"), L.t("MIDI playback (MMAPI audio/midi) is not available on this device/emulator. " +
                    "Editing and MIDI export still work.", "Проигрывание MIDI (MMAPI audio/midi) недоступно на этом устройстве/эмуляторе. " +
                    "Редактирование и сохранение MIDI работают."), AlertType.WARNING, null);
        }
    }

    private boolean startPlayback(byte[] midi, int bpm, int totalTicks, boolean loop, boolean isPreview,
                                  int previewColumn, boolean reportError, int colOffset) {
        if (midi == null || player == null) return false;
        stopPlaybackInternal();
        if (bpm < 50) bpm = 50;
        if (bpm > 200) bpm = 200;
        boolean ok;
        try {
            ok = player.play(midi, settings.volumePercent());
        } catch (Throwable t) {
            ok = false;
        }
        if (!ok) {
            if (reportError && !soundWarned) {
                soundWarned = true;
            }
            return false;
        }
        playing = true;
        previewMode = isPreview;
        playLoop = loop && !isPreview;
        previewCol = previewColumn;
        playColOffset = isPreview ? 0 : (colOffset < 0 ? 0 : colOffset);
        playCol = isPreview ? ((previewColumn >= 0) ? previewColumn : 0) : playColOffset;
        playBpm = bpm;
        playTotalTicks = totalTicks;
        playMidiBytes = midi;
        playStartMs = System.currentTimeMillis();
        playTotalMs = (long) totalTicks * 60000L / ((long) bpm * 192L);
        if (playTotalMs < 1) playTotalMs = 1;
        updateMainCommands();
        mainCanvas.setPlayback(playCol, true, previewMode);
        startTimerIfNeeded();
        return true;
    }

    private void startTimerIfNeeded() {
        if (timerStarted) return;
        timerStarted = true;
        timer = new Timer();
        timer.schedule(new TimerTask() {
            public void run() {
                if (playing && display != null) {
                    try {
                        display.callSerially(tickRunnable);
                    } catch (Throwable t) {
                    }
                }
            }
        }, 100, 100);
    }

    private void stopPlaybackInternal() {
        if (player != null) {
            try {
                player.stop();
            } catch (Throwable t) {
            }
        }
        playing = false;
        previewMode = false;
        playLoop = false;
        previewCol = -1;
        playCol = -1;
        playColOffset = 0;
        playMidiBytes = null;
        if (mainCanvas != null) {
            mainCanvas.setPlayback(-1, false, false);
        }
        updateMainCommands();
    }

    private void finishPlayback() {
        stopPlaybackInternal();
    }

    private void tickPlayback() {
        if (!playing || player == null) return;
        long now = System.currentTimeMillis();
        long elapsed = now - playStartMs;
        if (elapsed < 0) elapsed = 0;
        if (elapsed >= playTotalMs) {
            if (playLoop && !previewMode) {
                playStartMs += playTotalMs;
                if (now - playStartMs >= playTotalMs) playStartMs = now;
                boolean ok;
                try {
                    ok = player.play(playMidiBytes, settings.volumePercent());
                } catch (Throwable t) {
                    ok = false;
                }
                if (!ok) {
                    finishPlayback();
                    mainCanvas.setStatus(L.t("Playback stopped", "Проигрывание остановлено"));
                    return;
                }
                elapsed = System.currentTimeMillis() - playStartMs;
                if (elapsed < 0) elapsed = 0;
            } else {
                boolean wasPreview = previewMode;
                finishPlayback();
                if (display.getCurrent() == mainCanvas) {
                    mainCanvas.setStatus(wasPreview ? L.t("Preview finished", "Предпросмотр завершён")
                            : L.t("Playback finished", "Проигрывание завершено"));
                }
                return;
            }
        }
        int col;
        if (previewMode) {
            col = (previewCol >= 0) ? previewCol : 0;
        } else {
            long tick = elapsed * (long) playBpm * 192L / 60000L;
            int len = playTotalTicks / MidiUtil.TICKS_PER_BAR;
            if (len < 1) len = 1;
            int rel = (int) (tick / 768L);
            if (rel >= len) rel = len - 1;
            if (rel < 0) rel = 0;
            col = playColOffset + rel;
        }
        if (col != playCol) {
            playCol = col;
            mainCanvas.setPlayback(col, true, previewMode);
        }
    }

    // ---------------------------------------------------------------- file browser flows
    private Exporter getFileExporter() {
        if (fileExporter == null) {
            try {
                fileExporter = ExporterFactory.create();
            } catch (Throwable t) {
                return null;
            }
        }
        return fileExporter;
    }

    private void openFileBrowser(int purpose) {
        Exporter fs = getFileExporter();
        if (fs == null) {
            display.setCurrent(mainCanvas);
            mainCanvas.onSongChanged();
            showAlert(L.t("Files", "Файлы"), L.t("File system (JSR-75 FileConnection) is not available on this device/emulator.",
                    "Файловая система (JSR-75 FileConnection) недоступна на этом устройстве/эмуляторе."),
                    AlertType.WARNING, mainCanvas);
            return;
        }
        if (purpose == FileBrowserCanvas.PURPOSE_SAVE_SONG) {
            if (!banksOk) {
                showAlert(L.t("Save Song", "Сохранить песню"), L.t("Loop banks are not loaded.", "Банки лупов не загружены."),
                        AlertType.ERROR, mainCanvas);
                return;
            }
            if (song.trimmedLength() <= 0) {
                showAlert(L.t("Save Song", "Сохранить песню"), L.t("Song is empty.", "Песня пуста."),
                        AlertType.ERROR, mainCanvas);
                return;
            }
        }
        if (fileBrowserCanvas == null) {
            fileBrowserCanvas = new FileBrowserCanvas(this);
            fileBrowserCanvas.setCommandListener(this);
        }
        String title = (purpose == FileBrowserCanvas.PURPOSE_SAVE_SONG)
                ? L.t("Save Song", "Сохранить песню") : L.t("Load Song", "Загрузить песню");
        boolean ok;
        try {
            ok = fileBrowserCanvas.open(purpose, title, fs);
        } catch (Throwable t) {
            ok = false;
        }
        if (!ok) {
            display.setCurrent(mainCanvas);
            mainCanvas.onSongChanged();
            showAlert(L.t("Files", "Файлы"), L.t("Cannot access the file system (JSR-75 FileConnection).",
                    "Не удалось получить доступ к файловой системе (JSR-75 FileConnection)."),
                    AlertType.WARNING, mainCanvas);
            return;
        }
        fileBrowserCanvas.removeCommand(cmdSelect);
        fileBrowserCanvas.removeCommand(cmdCancel);
        fileBrowserCanvas.addCommand(cmdSelect);
        fileBrowserCanvas.addCommand(cmdCancel);
        display.setCurrent(fileBrowserCanvas);
    }

    public void fileBrowserPrimary() {
        if (fileBrowserCanvas != null) fileBrowserCanvas.activateSelected();
    }

    public void fileBrowserSaveHere() {
        if (fileBrowserCanvas == null) return;
        String dir = fileBrowserCanvas.getCurrentDir();
        if (dir == null) {
            fileBrowserCanvas.showMessage(L.t("Open a folder first", "Сначала откройте папку"));
            return;
        }
        openSaveNameForm(dir);
    }

    public void fileBrowserLoadFile(String url) {
        if (url != null) loadSongFromFile(url);
    }

    public void fileBrowserCancel() {
        display.setCurrent(mainCanvas);
        updateMainCommands();
        mainCanvas.onSongChanged();
        mainCanvas.setStatus(L.t("Cancelled", "Отменено"));
    }

    private void openSaveNameForm(String dirUrl) {
        pendingSaveDir = dirUrl;
        fileNameForm.setTitle(L.t("Save Song", "Сохранить песню"));
        fileNameExtItem.setText(L.t(".mid (fixed)", ".mid (фикс.)"));
        String base = lastSaveBase;
        if (base == null || base.length() == 0) base = "MusicDJ";
        fileNameField.setString(base);
        fileNameHintItem.setText(FileUtil.displayPath(dirUrl));
        try {
            plainMidiGroup.setSelectedIndex(0, false); // default: full MusicDJ MIDI with SEM1
        } catch (Throwable t) {
        }
        display.setCurrent(fileNameForm);
    }

    private static boolean isValidBaseName(String s) {
        if (s == null) return false;
        if (s.length() == 0 || s.length() > 48) return false;
        if (s.equals(".") || s.equals("..")) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < 32) return false;
            if (c == '/' || c == '\\' || c == ':' || c == '*' || c == '?' ||
                    c == '"' || c == '<' || c == '>' || c == '|') return false;
        }
        return true;
    }

    private void doFileSaveFromForm() {
        if (pendingSaveDir == null) return;
        String ext = ".mid";
        String base = fileNameField.getString();
        if (base == null) base = "";
        base = base.trim();
        if (base.toLowerCase().endsWith(ext)) {
            base = base.substring(0, base.length() - ext.length()).trim();
        }
        if (!isValidBaseName(base)) {
            showAlert(L.t("Save Song", "Сохранить песню"), L.t("Enter a valid file name (1-48 chars; no / \\ : * ? \" < > |).",
                    "Введите корректное имя файла (1–48 символов; без / \\ : * ? \" < > |)."),
                    AlertType.WARNING, fileNameForm);
            return;
        }
        String fileName = base + ext;
        String url = pendingSaveDir + FileUtil.encodeName(fileName);
        if (!banksOk) {
            showAlert(L.t("Save Song", "Сохранить песню"), L.t("Loop banks are not loaded.", "Банки лупов не загружены."),
                    AlertType.ERROR, fileNameForm);
            return;
        }
        if (song.trimmedLength() <= 0) {
            showAlert(L.t("Save Song", "Сохранить песню"), L.t("Song is empty.", "Песня пуста."),
                    AlertType.ERROR, fileNameForm);
            return;
        }
        boolean plain = false;
        try {
            plain = plainMidiGroup.isSelected(0);
        } catch (Throwable t) {
        }
        byte[] data = MidiUtil.buildSongMidi(song, banks, !plain);
        if (data == null) {
            showAlert(L.t("Save Song", "Сохранить песню"), L.t("Cannot build MIDI.", "Не удалось собрать MIDI."),
                    AlertType.ERROR, fileNameForm);
            return;
        }
        try {
            Exporter fs = getFileExporter();
            if (fs == null) throw new Exception("FileConnection (JSR-75) unavailable");
            fs.save(url, data);
        } catch (Throwable t) {
            showAlert(L.t("Save failed", "Ошибка сохранения"), L.t("Cannot write file:\n", "Не удалось записать файл:\n") +
                    FileUtil.displayPath(url) + "\n" + t.toString(), AlertType.ERROR, fileNameForm);
            return;
        }
        lastSaveBase = base;
        markSongSaved();
        mainCanvas.onSongChanged();
        mainCanvas.setStatus(L.t("Saved " + fileName + (plain ? " (plain)" : ""),
                "Сохранено: " + fileName + (plain ? " (простой MIDI)" : "")));
        Alert a = new Alert(L.t("Save Song", "Сохранить песню"),
                L.t("Saved " + data.length + " bytes\n", "Сохранено " + data.length + " байт\n") +
                FileUtil.displayPath(url) + (plain ? L.t("\n(plain MIDI, no SEM1)", "\n(простой MIDI, без SEM1)") : ""),
                null, AlertType.INFO);
        a.setTimeout(1800);
        display.setCurrent(a, mainCanvas);
    }

    private void loadSongFromFile(String url) {
        try {
            Exporter fs = getFileExporter();
            if (fs == null) throw new Exception("FileConnection (JSR-75) unavailable");
            byte[] data = fs.load(url);
            Song tmp = new Song();
            boolean ok = false;
            String low = url.toLowerCase();
            if (low.endsWith(".mid")) {
                MidiUtil.Parsed pm = MidiUtil.parse(data);
                if (pm != null && pm.sem1 != null) {
                    int cols = MidiUtil.loadSem1Into(tmp, pm.sem1);
                    if (cols > 0) {
                        tmp.bpm = MidiUtil.tempoFromParsed(pm);
                        ok = true;
                    }
                }
            } else if (data != null && data.length >= 4 && data[0] == 'M' && data[1] == 'D' &&
                    data[2] == 'J' && data[3] == '1') {
                boolean[] lp = new boolean[1];
                ok = ProjectStore.decodeBytes(data, tmp, lp);
            } else {
                ok = MdjCodec.fromBytes(data, tmp);
            }
            if (!ok) {
                showAlert(L.t("Load Song", "Загрузить песню"),
                        L.t("Not a MusicDJ project (.mdj) or MusicDJ MIDI with SEM1 chunk (.mid).",
                           "Это не проект MusicDJ (.mdj) и не MIDI MusicDJ с чанком SEM1 (.mid)."),
                        AlertType.WARNING, fileBrowserCanvas);
                return;
            }
            stopPlaybackInternal();
            song.copyFrom(tmp);
            markSongSaved();
            mainCanvas.setCursor(0, 0);
            display.setCurrent(mainCanvas);
            updateMainCommands();
            mainCanvas.onSongChanged();
            mainCanvas.setStatus(L.t("Loaded " + FileUtil.baseName(url), "Загружено: " + FileUtil.baseName(url)));
        } catch (Throwable t) {
            showAlert(L.t("Load failed", "Ошибка загрузки"), L.t("Cannot read file:\n", "Не удалось прочитать файл:\n") +
                    FileUtil.displayPath(url) + "\n" + t.toString(), AlertType.ERROR, fileBrowserCanvas);
        }
    }

    // ---------------------------------------------------------------- UI actions
    public void openOptions() {
        List l = new List(L.t("Menu", "Меню"), Choice.IMPLICIT);
        l.append(playing ? L.t("Stop", "Стоп") : L.t("Play", "Играть"), null);
        l.append(L.t("Tempo... (" + song.bpm + " BPM)", "Темп... (" + song.bpm + " BPM)"), null);
        l.append(L.t("Bars...", "Такты..."), null);
        l.append(L.t("Cells...", "Ячейки..."), null);
        l.append(L.t("Loop: " + (loopMode ? "On" : "Off"), "Цикл: " + (loopMode ? "Вкл" : "Выкл")), null);
        l.append(L.t("Save Song...", "Сохранить песню..."), null);
        l.append(L.t("Load Song...", "Загрузить песню..."), null);
        l.append(L.t("New Song", "Новая песня"), null);
        l.append(L.t("Load Demo", "Загрузить демо"), null);
        l.append(L.t("Settings...", "Настройки..."), null);
        l.append(L.t("Help / About", "Справка"), null);
        l.append(L.t("Exit", "Выход"), null);
        l.addCommand(cmdSelect);
        l.addCommand(cmdBack);
        l.setCommandListener(this);
        optionsList = l;
        display.setCurrent(l);
    }

    private void openSettings() {
        stopPlaybackInternal();
        display.setCurrent(settingsForm);
    }

    private void openTempo() {
        stopPlaybackInternal();
        int v = UIDraw.clamp(song.bpm - 50, 0, 150);
        tempoGauge.setValue(v);
        tempoGauge.setLabel(tempoLabel());
        display.setCurrent(tempoForm);
    }

    private int[] captureSongState() {
        int[] st = new int[2 + 4 * Song.MAX_COLS];
        st[0] = song.bpm;
        st[1] = song.cols;
        int p = 2;
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < Song.MAX_COLS; c++) {
                st[p++] = (c < song.cols) ? song.tile[r][c] : 0;
            }
        }
        return st;
    }

    private void markSongSaved() {
        savedSongState = captureSongState();
    }

    private boolean isSongUnsaved() {
        if (savedSongState == null) return true;
        int[] cur = captureSongState();
        if (cur.length != savedSongState.length) return true;
        for (int i = 0; i < cur.length; i++) {
            if (cur[i] != savedSongState[i]) return true;
        }
        return false;
    }

    private void requestExit() {
        if (isSongUnsaved()) {
            display.setCurrent(exitConfirmForm);
        } else {
            exitApp();
        }
    }

    private void exitApp() {
        stopPlaybackInternal();
        autoSave();
        if (timer != null) {
            timer.cancel();
            timer = null;
            timerStarted = false;
        }
        notifyDestroyed();
    }

    private void doMenuAction(int idx) {
        if (idx == OPT_PLAY) {
            display.setCurrent(mainCanvas);
            updateMainCommands();
            mainCanvas.onSongChanged();
            togglePlayStop();
            return;
        }
        if (idx == OPT_TEMPO) {
            openTempo();
            return;
        }
        if (idx == OPT_BARS) {
            display.setCurrent(mainCanvas);
            updateMainCommands();
            mainCanvas.onSongChanged();
            openBarsMenu();
            return;
        }
        if (idx == OPT_BLOCKS) {
            display.setCurrent(mainCanvas);
            updateMainCommands();
            mainCanvas.onSongChanged();
            openBlocksMenu();
            return;
        }
        if (idx == OPT_HELP) {
            stopPlaybackInternal();
            display.setCurrent(helpForm);
            return;
        }
        if (idx == OPT_EXIT) {
            stopPlaybackInternal();
            requestExit();
            return;
        }
        if (idx == OPT_SAVE) {
            stopPlaybackInternal();
            display.setCurrent(mainCanvas);
            updateMainCommands();
            mainCanvas.onSongChanged();
            openFileBrowser(FileBrowserCanvas.PURPOSE_SAVE_SONG);
            return;
        }
        if (idx == OPT_LOAD) {
            stopPlaybackInternal();
            display.setCurrent(mainCanvas);
            updateMainCommands();
            mainCanvas.onSongChanged();
            openFileBrowser(FileBrowserCanvas.PURPOSE_LOAD_SONG);
            return;
        }
        if (idx == OPT_SETTINGS) {
            stopPlaybackInternal();
            display.setCurrent(mainCanvas);
            updateMainCommands();
            mainCanvas.onSongChanged();
            openSettings();
            return;
        }

        stopPlaybackInternal();
        String msg = null;
        switch (idx) {
            case OPT_LOOP:
                loopMode = !loopMode;
                ProjectStore.saveLoopPref(loopMode);
                msg = loopMode ? L.t("Loop playback on", "Цикл включён") : L.t("Loop playback off", "Цикл выключен");
                break;
            case OPT_NEW:
                song.reset(15);
                song.bpm = 80;
                mainCanvas.setCursor(0, 0);
                markSongSaved();
                msg = L.t("New song", "Новая песня");
                break;
            case OPT_DEMO:
                loadDemoToSong();
                mainCanvas.setCursor(0, 0);
                markSongSaved();
                msg = L.t("Demo loaded", "Демо загружено");
                break;
            default:
                break;
        }
        display.setCurrent(mainCanvas);
        updateMainCommands();
        mainCanvas.onSongChanged();
        if (msg != null) mainCanvas.setStatus(msg);
    }

    private void showAlert(String title, String text, AlertType type, Displayable next) {
        try {
            Alert a = new Alert(title, text, null, type);
            a.setTimeout(next == null ? 3000 : 2200);
            if (next == null) next = display.getCurrent();
            if (next == null) next = mainCanvas;
            a.setCommandListener(this);
            display.setCurrent(a, next);
        } catch (Throwable t) {
        }
    }

    // ---------------------------------------------------------------- listeners
    public void itemStateChanged(Item item) {
        if (item == tempoGauge) {
            int v = 50 + tempoGauge.getValue();
            if (v < 50) v = 50;
            if (v > 200) v = 200;
            if (v != song.bpm) {
                song.bpm = v;
                tempoGauge.setLabel(tempoLabel());
            }
        } else if (item == startGroup) {
            int idx = startGroup.getSelectedIndex();
            if (idx >= 0 && idx <= AppSettings.START_NEW_SONG && settings.startWith != idx) {
                settings.startWith = idx;
                settings.save();
            }
        } else if (item == langGroup) {
            int idx = langGroup.getSelectedIndex();
            int nl = (idx == 1) ? L.RUSSIAN : L.ENGLISH;
            if (nl != settings.language) {
                settings.language = nl;
                L.language = nl;
                settings.save();
                rebuildForLanguage();
                display.setCurrent(settingsForm);
            }
        } else if (item == volumeGauge) {
            int lv = volumeGauge.getValue() + 1;
            if (lv >= 1 && lv <= AppSettings.VOLUME_LEVELS && settings.volumeLevel != lv) {
                settings.volumeLevel = lv;
                volumeGauge.setLabel(volumeLabel());
                settings.save();
            }
        } else if (item == swapGroup) {
            int idx = swapGroup.getSelectedIndex();
            boolean sw = (idx == 1);
            if (settings.swapPlaySelect != sw) {
                settings.swapPlaySelect = sw;
                settings.save();
                updateMainCommands();
            }
        }
    }

    public void commandAction(Command c, Displayable d) {
        if (d == mainCanvas) {
            int mode = mainCanvas.getMode();
            if (mode == MainCanvas.MODE_NORMAL) {
                if (c == cmdBlock) {
                    openPicker(mainCanvas.getCursorRow(), mainCanvas.getCursorCol());
                } else if (c == cmdPlay || c == cmdStop) {
                    togglePlayStop();
                } else if (c == cmdMore) {
                    openOptions();
                }
            } else {
                if (c == cmdSelect || c == cmdOk) {
                    mainEditPrimary();
                } else if (c == cmdBack) {
                    mainEditFinish();
                } else if (c == cmdCancel) {
                    mainEditCancel();
                }
            }
            return;
        }
        if (d == pickerCanvas) {
            if (c == cmdInsert) {
                pickerCanvas.confirmInsert();
            } else if (c == cmdBack) {
                stopPlaybackInternal();
                display.setCurrent(mainCanvas);
                updateMainCommands();
                mainCanvas.onSongChanged();
            }
            return;
        }
        if (d == actionMenuCanvas) {
            if (c == cmdCancel) {
                actionMenuChoose(-1);
            } else if (c == cmdSelect) {
                actionMenuChoose(actionMenuCanvas.getSelectedIndex());
            }
            return;
        }
        if (d == optionsList) {
            if (c == cmdBack) {
                display.setCurrent(mainCanvas);
                updateMainCommands();
                mainCanvas.onSongChanged();
            } else {
                int idx = optionsList.getSelectedIndex();
                doMenuAction(idx);
            }
            return;
        }
        if (d == fileBrowserCanvas) {
            if (c == cmdCancel) {
                fileBrowserCancel();
            } else if (c == cmdSelect) {
                fileBrowserPrimary();
            }
            return;
        }
        if (d == fileNameForm) {
            if (c == cmdSave || c == cmdSelect || c == cmdOk) {
                doFileSaveFromForm();
            } else if (c == cmdCancel) {
                display.setCurrent(fileBrowserCanvas);
            }
            return;
        }
        if (d == tempoForm) {
            if (c == cmdOk || c == cmdBack) {
                display.setCurrent(mainCanvas);
                updateMainCommands();
                mainCanvas.onSongChanged();
                mainCanvas.setStatus(L.t("Tempo: " + song.bpm + " BPM", "Темп: " + song.bpm + " BPM"));
            }
            return;
        }
        if (d == helpForm) {
            if (c == cmdOk || c == cmdBack) {
                display.setCurrent(mainCanvas);
                updateMainCommands();
                mainCanvas.onSongChanged();
            }
            return;
        }
        if (d == exitConfirmForm) {
            if (c == cmdExitYes) {
                exitApp();
            } else if (c == cmdCancel) {
                display.setCurrent(mainCanvas);
                updateMainCommands();
                mainCanvas.onSongChanged();
            }
            return;
        }
        if (d == settingsForm) {
            if (c == cmdOk || c == cmdBack) {
                settings.save();
                display.setCurrent(mainCanvas);
                updateMainCommands();
                mainCanvas.onSongChanged();
                mainCanvas.setStatus(L.t("Settings saved", "Настройки сохранены"));
            }
            return;
        }
    }
}
