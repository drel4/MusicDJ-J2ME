package com.musicdj;

/** Isolates the optional JSR-75 FileConnection classes. */
public class ExporterFactory {
    public static Exporter create() {
        return new FileExporter();
    }
}
