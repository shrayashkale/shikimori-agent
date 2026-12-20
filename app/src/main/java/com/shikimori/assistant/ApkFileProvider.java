package com.shikimori.assistant;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Minimal FileProvider equivalent (project has no AndroidX dependency).
 * Serves only files inside cacheDir/updates or filesDir/updates, so the
 * package installer can read the downloaded update APK via a content://
 * URI with FLAG_GRANT_READ_URI_PERMISSION. Paths mirror res/xml/file_paths.xml.
 */
public class ApkFileProvider extends ContentProvider {
    public static final String AUTHORITY = "com.shikimori.agent.fileprovider";

    public static Uri uriForFile(File f) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY)
                .appendPath(f.getName()).build();
    }

    private File resolve(Uri uri) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || name.contains("/") || name.contains("..")) {
            throw new FileNotFoundException("bad path");
        }
        File[] dirs = {new File(getContext().getCacheDir(), "updates"),
                new File(getContext().getFilesDir(), "updates")};
        for (File dir : dirs) {
            File f = new File(dir, name);
            try {
                if (f.getCanonicalPath().startsWith(dir.getCanonicalPath())
                        && f.isFile()) return f;
            } catch (Exception ignored) { }
        }
        throw new FileNotFoundException(name);
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        return ParcelFileDescriptor.open(resolve(uri),
                ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        return null;
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
