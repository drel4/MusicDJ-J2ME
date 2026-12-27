package com.musicdj;

/** One entry returned by the file system (plain data, no JSR-75 imports). */
public class FsEntry {
    public String name;
    public String url;
    public boolean directory;

    public FsEntry(String name, String url, boolean directory) {
        this.name = name;
        this.url = url;
        this.directory = directory;
    }
}
