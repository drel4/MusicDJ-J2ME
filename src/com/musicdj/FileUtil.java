package com.musicdj;

import java.io.UnsupportedEncodingException;

/** Small URL/path helpers for JSR-75 file names and display. */
public class FileUtil {
    private static final char[] HEX = {'0', '1', '2', '3', '4', '5', '6', '7', '8', '9', 'A', 'B', 'C', 'D', 'E', 'F'};

    /** Percent-encodes a single path segment (UTF-8) for use in a file:// URL. */
    public static String encodeName(String name) {
        if (name == null) return "";
        byte[] bytes;
        try {
            bytes = name.getBytes("UTF-8");
        } catch (UnsupportedEncodingException e) {
            bytes = name.getBytes();
        }
        StringBuffer sb = new StringBuffer(bytes.length * 2);
        for (int i = 0; i < bytes.length; i++) {
            int c = bytes[i] & 0xff;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') ||
                    c == '-' || c == '_' || c == '.' || c == '!' || c == '~' || c == '*' ||
                    c == '\'' || c == '(' || c == ')') {
                sb.append((char) c);
            } else {
                sb.append('%');
                sb.append(HEX[(c >> 4) & 15]);
                sb.append(HEX[c & 15]);
            }
        }
        return sb.toString();
    }

    /** file:///root/sub/file.mdj -> /root/sub/file.mdj */
    public static String displayPath(String url) {
        if (url == null) return "";
        String p = url;
        if (p.startsWith("file://")) p = p.substring(7);
        if (p.length() == 0) return "/";
        return p;
    }

    /** Last path segment of a URL (not URL-decoded; used only for short status labels). */
    public static String baseName(String url) {
        if (url == null) return "";
        int end = url.length();
        while (end > 0 && url.charAt(end - 1) == '/') end--;
        int idx = url.lastIndexOf('/', end - 1);
        if (idx < 0) return url.substring(0, end);
        return url.substring(idx + 1, end);
    }
}
