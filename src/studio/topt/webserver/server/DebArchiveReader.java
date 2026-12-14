package studio.topt.webserver.server;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.zip.GZIPInputStream;

/**
 * Read-only Debian .deb package browser.
 *
 * Debian packages are ar containers. This reader exposes their top-level ar
 * members and expands uncompressed and gzip-compressed control/data tarballs.
 * XZ/Zstandard/BZip2 members remain visible and downloadable, but require a
 * decoder not bundled in this application before their inner tar tree can be
 * expanded.
 */
public final class DebArchiveReader {
    private static final byte[] AR_MAGIC = new byte[]{'!','<','a','r','c','h','>','\n'};
    private static final int AR_HEADER_SIZE = 60;
    private static final int TAR_BLOCK = 512;
    private static final int MAX_AR_MEMBERS = 256;
    private static final int MAX_TAR_ENTRIES = 20000;
    private static final long MAX_TAR_CACHE_BYTES = 2L * 1024L * 1024L * 1024L;

    private DebArchiveReader() {}

    public static final class Entry {
        public final String name;
        public final boolean directory;
        public final long size;
        public final long compressedSize;
        public final long lastModified;

        Entry(String name, boolean directory, long size, long compressedSize, long lastModified) {
            this.name = name;
            this.directory = directory;
            this.size = Math.max(0L, size);
            this.compressedSize = Math.max(0L, compressedSize);
            this.lastModified = Math.max(0L, lastModified);
        }
    }

    private static final class ArMember {
        final String name;
        final long offset;
        final long size;
        ArMember(String name, long offset, long size) { this.name = name; this.offset = offset; this.size = size; }
    }

    private static final class TarEntry {
        final String name;
        final boolean directory;
        final long size;
        final long dataOffset;
        final long lastModified;
        TarEntry(String name, boolean directory, long size, long dataOffset, long lastModified) {
            this.name = name; this.directory = directory; this.size = size; this.dataOffset = dataOffset; this.lastModified = lastModified;
        }
    }

    public static List<Entry> list(File debFile, File cacheDir, List<String> notices) throws IOException {
        if (debFile == null || !debFile.isFile()) throw new IOException("Debian package not found");
        List<ArMember> members = readArMembers(debFile);
        List<Entry> result = new ArrayList<>();
        for (ArMember member : members) {
            result.add(new Entry(member.name, false, member.size, member.size, 0L));
            String section = tarSection(member.name);
            if (section == null) continue;
            File tarFile = materializeTar(debFile, member, cacheDir);
            if (tarFile == null) {
                if (notices != null) notices.add(member.name + " uses a compression format that this build can list and download but cannot expand internally.");
                continue;
            }
            List<TarEntry> tarEntries = readTarEntries(tarFile);
            for (TarEntry tar : tarEntries) {
                String name = section + "/" + tar.name;
                result.add(new Entry(name, tar.directory, tar.size, tar.size, tar.lastModified));
                if (result.size() >= MAX_TAR_ENTRIES) {
                    if (notices != null) notices.add("The package listing was limited to " + MAX_TAR_ENTRIES + " entries for safety.");
                    return result;
                }
            }
        }
        return result;
    }

    public static File materializeEntry(File debFile, String requestedName, File cacheDir) throws IOException {
        String name = safeName(requestedName);
        if (name.isEmpty()) throw new IOException("Invalid package entry name");
        List<ArMember> members = readArMembers(debFile);
        for (ArMember member : members) {
            if (member.name.equals(name)) return copyRangeToCache(debFile, member.offset, member.size, cacheDir,
                    cacheKey(debFile, name));
        }

        int slash = name.indexOf('/');
        if (slash <= 0 || slash == name.length() - 1) throw new IOException("Package entry not found");
        String section = name.substring(0, slash);
        String innerName = safeName(name.substring(slash + 1));
        if (!("control".equals(section) || "data".equals(section)) || innerName.isEmpty()) {
            throw new IOException("Package entry not found");
        }
        ArMember target = null;
        for (ArMember member : members) {
            if (section.equals(tarSection(member.name))) { target = member; break; }
        }
        if (target == null) throw new IOException("Package section not found");
        File tarFile = materializeTar(debFile, target, cacheDir);
        if (tarFile == null) throw new IOException("This package section uses XZ, Zstandard or BZip2 compression, which is not supported for nested browsing in this build. You can still download the original compressed section.");
        for (TarEntry entry : readTarEntries(tarFile)) {
            if (!entry.name.equals(innerName)) continue;
            if (entry.directory) throw new IOException("Package entry is a folder");
            return copyRangeToCache(tarFile, entry.dataOffset, entry.size, cacheDir,
                    cacheKey(debFile, name));
        }
        throw new IOException("Package entry not found");
    }

    private static List<ArMember> readArMembers(File file) throws IOException {
        List<ArMember> members = new ArrayList<>();
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            if (raf.length() < AR_MAGIC.length) throw new IOException("Invalid Debian package: ar header is missing");
            byte[] magic = new byte[AR_MAGIC.length];
            raf.readFully(magic);
            for (int i = 0; i < magic.length; i++) if (magic[i] != AR_MAGIC[i]) throw new IOException("This .deb file does not have a valid ar container");
            String longNames = null;
            int count = 0;
            while (raf.getFilePointer() + AR_HEADER_SIZE <= raf.length() && count < MAX_AR_MEMBERS) {
                long headerPos = raf.getFilePointer();
                byte[] header = new byte[AR_HEADER_SIZE];
                raf.readFully(header);
                if (header[58] != '`' || header[59] != '\n') throw new IOException("Invalid ar member header");
                String rawName = ascii(header, 0, 16).trim();
                long size = parseDecimal(ascii(header, 48, 10).trim());
                long dataOffset = headerPos + AR_HEADER_SIZE;
                if (size < 0 || dataOffset + size > raf.length()) throw new IOException("Invalid ar member size");
                if ("//".equals(rawName)) {
                    if (size > 1024L * 1024L) throw new IOException("ar long-name table is too large");
                    byte[] data = new byte[(int) size];
                    raf.seek(dataOffset); raf.readFully(data);
                    longNames = new String(data, StandardCharsets.ISO_8859_1);
                } else if (!rawName.equals("/") && !rawName.equals("/SYM64/")) {
                    String name = rawName;
                    if (name.startsWith("/") && name.length() > 1 && isDigits(name.substring(1))) {
                        int offset = Integer.parseInt(name.substring(1));
                        if (longNames == null || offset < 0 || offset >= longNames.length()) throw new IOException("Invalid ar long-name reference");
                        int end = longNames.indexOf("/\n", offset);
                        if (end < 0) end = longNames.indexOf('\n', offset);
                        if (end < 0) end = longNames.length();
                        name = longNames.substring(offset, end);
                    } else if (name.endsWith("/")) {
                        name = name.substring(0, name.length() - 1);
                    }
                    name = safeName(name);
                    if (!name.isEmpty()) members.add(new ArMember(name, dataOffset, size));
                    count++;
                }
                raf.seek(dataOffset + size + (size & 1L));
            }
        }
        return members;
    }

    private static String tarSection(String memberName) {
        String lower = memberName.toLowerCase(Locale.ROOT);
        if (lower.startsWith("control.tar")) return "control";
        if (lower.startsWith("data.tar")) return "data";
        return null;
    }

    private static File materializeTar(File debFile, ArMember member, File cacheDir) throws IOException {
        String lower = member.name.toLowerCase(Locale.ROOT);
        boolean gzip = lower.endsWith(".gz") || lower.endsWith(".tgz");
        boolean plainTar = lower.endsWith(".tar");
        if (!gzip && !plainTar) return null;
        ensureDirectory(cacheDir);
        String suffix = ".tar";
        File tarFile = new File(cacheDir, cacheKey(debFile, member.name) + suffix);
        if (tarFile.isFile()) return tarFile;
        File part = new File(cacheDir, cacheKey(debFile, member.name) + ".tar.part");
        if (part.exists() && !part.delete()) throw new IOException("Could not clear temporary package cache");
        try (InputStream raw = new BoundedFileInputStream(debFile, member.offset, member.size);
             InputStream in = gzip ? new GZIPInputStream(new BufferedInputStream(raw)) : new BufferedInputStream(raw);
             OutputStream out = new BufferedOutputStream(new FileOutputStream(part))) {
            byte[] buffer = new byte[64 * 1024];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > MAX_TAR_CACHE_BYTES) throw new IOException("Expanded Debian package section exceeds the 2 GiB safety limit");
                out.write(buffer, 0, read);
            }
        } catch (IOException e) {
            part.delete();
            throw e;
        }
        if (!part.renameTo(tarFile)) {
            try (InputStream in = new FileInputStream(part); OutputStream out = new FileOutputStream(tarFile)) { copy(in, out); }
            part.delete();
        }
        return tarFile;
    }

    private static List<TarEntry> readTarEntries(File tarFile) throws IOException {
        List<TarEntry> entries = new ArrayList<>();
        try (RandomAccessFile raf = new RandomAccessFile(tarFile, "r")) {
            long position = 0;
            String pendingLongName = null;
            while (position + TAR_BLOCK <= raf.length() && entries.size() < MAX_TAR_ENTRIES) {
                raf.seek(position);
                byte[] header = new byte[TAR_BLOCK];
                raf.readFully(header);
                if (isZeroBlock(header)) break;
                String name = readTarString(header, 0, 100);
                String prefix = readTarString(header, 345, 155);
                if (!prefix.isEmpty()) name = prefix + "/" + name;
                long size = parseOctal(header, 124, 12);
                long mtime = parseOctal(header, 136, 12) * 1000L;
                int type = header[156] & 0xff;
                long dataOffset = position + TAR_BLOCK;
                if (size < 0 || dataOffset + size > raf.length()) throw new IOException("Invalid tar member size in Debian package");
                if (type == 'L') {
                    if (size <= 65536L) {
                        byte[] longName = new byte[(int) size]; raf.seek(dataOffset); raf.readFully(longName);
                        pendingLongName = new String(longName, StandardCharsets.UTF_8).replace("\u0000", "").trim();
                    }
                } else if (type == 'x' || type == 'g') {
                    // PAX metadata records are intentionally skipped; following USTAR names remain browseable.
                } else {
                    if (pendingLongName != null && !pendingLongName.isEmpty()) { name = pendingLongName; pendingLongName = null; }
                    name = safeName(name);
                    if (!name.isEmpty()) {
                        boolean directory = type == '5' || name.endsWith("/");
                        if (name.endsWith("/")) name = name.substring(0, name.length() - 1);
                        entries.add(new TarEntry(name, directory, size, dataOffset, mtime));
                    }
                }
                long padded = (size + (TAR_BLOCK - 1L)) / TAR_BLOCK * TAR_BLOCK;
                position = dataOffset + padded;
            }
        }
        return entries;
    }

    private static File copyRangeToCache(File source, long offset, long size, File cacheDir, String key) throws IOException {
        ensureDirectory(cacheDir);
        File output = new File(cacheDir, key + ".entry");
        if (output.isFile() && output.length() == size) return output;
        File part = new File(cacheDir, key + ".entry.part");
        if (part.exists()) part.delete();
        try (RandomAccessFile raf = new RandomAccessFile(source, "r"); OutputStream out = new BufferedOutputStream(new FileOutputStream(part))) {
            raf.seek(offset);
            byte[] buffer = new byte[64 * 1024];
            long remaining = size;
            while (remaining > 0) {
                int read = raf.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                if (read < 0) throw new EOFException("Package entry ended unexpectedly");
                out.write(buffer, 0, read);
                remaining -= read;
            }
        }
        if (!part.renameTo(output)) {
            try (InputStream in = new FileInputStream(part); OutputStream out = new FileOutputStream(output)) { copy(in, out); }
            part.delete();
        }
        return output;
    }

    private static String cacheKey(File debFile, String member) throws IOException {
        String text = debFile.getCanonicalPath() + "\n" + debFile.length() + "\n" + debFile.lastModified() + "\n" + member;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest) hex.append(String.format(Locale.ROOT, "%02x", b & 0xff));
            return hex.toString();
        } catch (Exception e) { throw new IOException("Could not create Debian cache key", e); }
    }

    private static void ensureDirectory(File directory) throws IOException {
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Could not create Debian viewer cache");
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[64 * 1024]; int read;
        while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
        out.flush();
    }

    private static String safeName(String name) {
        if (name == null) return "";
        String value = name.replace('\\', '/').trim();
        while (value.startsWith("/")) value = value.substring(1);
        if (value.indexOf('\u0000') >= 0) return "";
        String[] parts = value.split("/");
        StringBuilder normalized = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty() || ".".equals(part)) continue;
            if ("..".equals(part)) return "";
            if (normalized.length() > 0) normalized.append('/');
            normalized.append(part);
        }
        return normalized.toString();
    }

    private static String ascii(byte[] bytes, int offset, int length) {
        return new String(bytes, offset, length, StandardCharsets.ISO_8859_1);
    }

    private static boolean isDigits(String value) {
        if (value.isEmpty()) return false;
        for (int i=0;i<value.length();i++) if (!Character.isDigit(value.charAt(i))) return false;
        return true;
    }

    private static long parseDecimal(String value) throws IOException {
        try { return Long.parseLong(value); } catch (Exception e) { throw new IOException("Invalid ar member size", e); }
    }

    private static long parseOctal(byte[] bytes, int offset, int length) {
        long value = 0;
        boolean started = false;
        for (int i=offset;i<offset+length;i++) {
            int c = bytes[i] & 0xff;
            if (c == 0 || c == ' ') { if (started) break; else continue; }
            if (c < '0' || c > '7') break;
            started = true;
            value = (value << 3) + (c - '0');
        }
        return value;
    }

    private static String readTarString(byte[] bytes, int offset, int length) {
        int end = offset;
        while (end < offset + length && bytes[end] != 0) end++;
        return new String(bytes, offset, end - offset, StandardCharsets.UTF_8).trim();
    }

    private static boolean isZeroBlock(byte[] bytes) {
        for (byte b : bytes) if (b != 0) return false;
        return true;
    }

    private static final class BoundedFileInputStream extends InputStream {
        private final RandomAccessFile file;
        private long remaining;
        BoundedFileInputStream(File source, long offset, long length) throws IOException {
            file = new RandomAccessFile(source, "r"); file.seek(offset); remaining = length;
        }
        @Override public int read() throws IOException {
            if (remaining <= 0) return -1;
            int value = file.read(); if (value >= 0) remaining--; return value;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) return -1;
            int count = file.read(b, off, (int)Math.min((long)len, remaining));
            if (count > 0) remaining -= count;
            return count;
        }
        @Override public void close() throws IOException { file.close(); }
    }
}
