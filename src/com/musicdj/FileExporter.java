package com.musicdj;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Enumeration;
import java.util.Vector;
import javax.microedition.io.Connector;
import javax.microedition.io.file.FileConnection;
import javax.microedition.io.file.FileSystemRegistry;

/** JSR-75 FileConnection implementation: save, load, list roots and directories. */
public class FileExporter implements Exporter {
    public void save(String url, byte[] data) throws Exception {
        if (url == null) throw new IllegalArgumentException("empty file URL");
        url = url.trim();
        if (!url.startsWith("file://")) {
            throw new IllegalArgumentException("URL must start with file://");
        }
        // JSR-75 FileConnection: Connector.WRITE is "write only" on some VMs (Samsung SHP)
        // and calling exists()/truncate() on it throws IllegalModeException
        // ("Connection is write only"). Open READ_WRITE first; fall back to WRITE only
        // for implementations that refuse READ_WRITE on new files.
        Throwable first = null;
        try {
            writeFile(url, data, Connector.READ_WRITE);
            return;
        } catch (Throwable t) {
            first = t;
        }
        try {
            writeFile(url, data, Connector.WRITE);
        } catch (Throwable t2) {
            String msg = (first != null ? first.toString() : "") +
                    (first != null && t2 != null ? " / " : "") +
                    (t2 != null ? t2.toString() : "");
            throw new IOException(msg);
        }
    }

    private void writeFile(String url, byte[] data, int mode) throws Exception {
        FileConnection fc = null;
        OutputStream os = null;
        try {
            fc = (FileConnection) Connector.open(url, mode);
            try {
                if (!fc.exists()) fc.create();
            } catch (Throwable t) {
                if (mode == Connector.WRITE) {
                    // write-only connection cannot call exists(): try create() blindly
                    try {
                        fc.create();
                    } catch (Throwable t2) {
                    }
                } else {
                    if (t instanceof Exception) throw (Exception) t;
                    throw new IOException(t.toString());
                }
            }
            try {
                fc.truncate(0);
            } catch (Throwable t) {
                // some implementations do not allow truncate before openOutputStream; overwrite below
            }
            os = fc.openOutputStream();
            os.write(data);
            os.flush();
        } finally {
            if (os != null) {
                try {
                    os.close();
                } catch (Throwable t) {
                }
            }
            if (fc != null) {
                try {
                    fc.close();
                } catch (Throwable t) {
                }
            }
        }
    }

    public byte[] load(String url) throws Exception {
        if (url == null) throw new IllegalArgumentException("empty file URL");
        FileConnection fc = null;
        InputStream in = null;
        try {
            fc = (FileConnection) Connector.open(url, Connector.READ);
            if (!fc.exists()) throw new IOException("File does not exist");
            if (fc.isDirectory()) throw new IOException("Not a file");
            in = fc.openInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable t) {
                }
            }
            if (fc != null) {
                try {
                    fc.close();
                } catch (Throwable t) {
                }
            }
        }
    }

    public String[] listRoots() throws Exception {
        Enumeration e = FileSystemRegistry.listRoots();
        Vector v = new Vector();
        if (e != null) {
            while (e.hasMoreElements()) {
                Object o = e.nextElement();
                if (o != null) v.addElement(o.toString());
            }
        }
        String[] out = new String[v.size()];
        for (int i = 0; i < out.length; i++) out[i] = (String) v.elementAt(i);
        return out;
    }

    public FsEntry[] list(String dirUrl) throws Exception {
        if (dirUrl == null) throw new IllegalArgumentException("empty dir URL");
        if (!dirUrl.endsWith("/")) dirUrl = dirUrl + "/";
        FileConnection fc = null;
        try {
            fc = (FileConnection) Connector.open(dirUrl, Connector.READ);
            if (!fc.exists()) throw new IOException("Folder does not exist");
            if (!fc.isDirectory()) throw new IOException("Not a folder");
            Enumeration e = fc.list("*", false);
            Vector v = new Vector();
            if (e != null) {
                while (e.hasMoreElements()) {
                    Object o = e.nextElement();
                    if (o == null) continue;
                    String name = o.toString();
                    // Some implementations (e.g. KEmulator) return directory names with a trailing '/'.
                    boolean nameHasSlash = name.endsWith("/");
                    while (name.endsWith("/")) name = name.substring(0, name.length() - 1);
                    if (name.length() == 0 || name.equals(".") || name.equals("..")) continue;
                    String childUrl = dirUrl + FileUtil.encodeName(name);
                    boolean isDir = nameHasSlash;
                    if (!isDir) {
                        FileConnection child = null;
                        try {
                            child = (FileConnection) Connector.open(childUrl, Connector.READ);
                            if (child.exists()) isDir = child.isDirectory();
                        } catch (Throwable t) {
                            isDir = false;
                        } finally {
                            if (child != null) {
                                try {
                                    child.close();
                                } catch (Throwable t) {
                                }
                            }
                        }
                    }
                    if (isDir) childUrl = childUrl + "/";
                    v.addElement(new FsEntry(name, childUrl, isDir));
                }
            }
            FsEntry[] out = new FsEntry[v.size()];
            for (int i = 0; i < out.length; i++) out[i] = (FsEntry) v.elementAt(i);
            return out;
        } finally {
            if (fc != null) {
                try {
                    fc.close();
                } catch (Throwable t) {
                }
            }
        }
    }
}
