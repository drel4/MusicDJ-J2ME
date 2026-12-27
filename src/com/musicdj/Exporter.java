package com.musicdj;

/**
 * File system access API kept free of JSR-75 / MMAPI types, so the MIDlet can still run
 * (and show a friendly message) on devices/emulators without FileConnection.
 */
public interface Exporter {
    void save(String url, byte[] data) throws Exception;

    byte[] load(String url) throws Exception;

    /** Names returned by FileSystemRegistry.listRoots() (e.g. "root/", "c:/"). */
    String[] listRoots() throws Exception;

    /** Lists directories and files in a directory URL (names are not URL-encoded). */
    FsEntry[] list(String dirUrl) throws Exception;
}
