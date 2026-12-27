package com.musicdj;

/** Tiny localization helper: English (default) and Russian. */
public class L {
    public static final int ENGLISH = 0;
    public static final int RUSSIAN = 1;

    public static int language = ENGLISH;

    public static boolean isRu() {
        return language == RUSSIAN;
    }

    /** Returns the Russian string when Russian is selected, otherwise English. */
    public static String t(String en, String ru) {
        return language == RUSSIAN ? ru : en;
    }

    public static String instName(int i) {
        if (language == RUSSIAN) {
            switch (i) {
                case 0: return "Ударные";
                case 1: return "Басы";
                case 2: return "Аккорды";
                case 3: return "Акценты";
                default: return "";
            }
        }
        switch (i) {
            case 0: return "Drums";
            case 1: return "Basses";
            case 2: return "Chords";
            case 3: return "Accents";
            default: return "";
        }
    }

    public static String catName(int i) {
        if (language == RUSSIAN) {
            switch (i) {
                case 0: return "Интро";
                case 1: return "Куплет";
                case 2: return "Припев";
                case 3: return "Брейк";
                default: return "";
            }
        }
        switch (i) {
            case 0: return "Intro";
            case 1: return "Verse";
            case 2: return "Chorus";
            case 3: return "Break";
            default: return "";
        }
    }

    public static String catShort(int i) {
        if (language == RUSSIAN) {
            switch (i) {
                case 0: return "Инт";
                case 1: return "Куп";
                case 2: return "При";
                case 3: return "Брк";
                default: return "";
            }
        }
        switch (i) {
            case 0: return "Int";
            case 1: return "Ver";
            case 2: return "Cho";
            case 3: return "Brk";
            default: return "";
        }
    }

    public static String layersNotes(int layers, int notes) {
        if (language == RUSSIAN) {
            return "Слоёв: " + layers + ", нот: " + notes;
        }
        return layers + (layers == 1 ? " layer, " : " layers, ") + notes + " notes";
    }
}
