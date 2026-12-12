package io.github.abdurazaaqmohammed.util.misc;

import android.app.backup.BackupAgent;
import android.app.backup.BackupDataInput;
import android.app.backup.BackupDataOutput;
import android.app.backup.BackupManager;
import android.app.backup.FullBackupDataOutput;
import android.content.Context;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import androidx.preference.PreferenceManager;

import java.io.File;
import java.io.IOException;

/**
 * BackupAgent making Android / Google Drive backup explicitly opt-in (off by
 * default) while guarding against stale cloud-restored internal state that
 * would otherwise bypass {@link io.github.abdurazaaqmohammed.ui.main.FirstRunSetupHelper}
 * or overwrite newer local backups.
 */
public final class MpBackupAgent extends BackupAgent {

    public static final String PREF_CLOUD_BACKUP_ENABLED = "cloud_backup_enabled";

    public static boolean isCloudBackupEnabled(Context context) {
        if (context == null) return false;
        try {
            return PreferenceManager.getDefaultSharedPreferences(context)
                    .getBoolean(PREF_CLOUD_BACKUP_ENABLED, false);
        } catch (Exception ignored) {
            return false;
        }
    }

    public static void setCloudBackupEnabled(Context context, boolean enabled) {
        if (context == null) return;
        PreferenceManager.getDefaultSharedPreferences(context)
                .edit()
                .putBoolean(PREF_CLOUD_BACKUP_ENABLED, enabled)
                .apply();
        try {
            new BackupManager(context).dataChanged();
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onBackup(ParcelFileDescriptor oldState, BackupDataOutput data,
                         ParcelFileDescriptor newState) {
        // Auto-backup uses full backup; no key/value transport needed.
    }

    @Override
    public void onRestore(BackupDataInput data, int appVersionCode,
                          ParcelFileDescriptor newState) {
        // Auto-backup uses full restore; handled via onRestoreFinished.
    }

    @Override
    public void onFullBackup(FullBackupDataOutput data) throws IOException {
        if (!isCloudBackupEnabled(this)) {
            return;
        }
        super.onFullBackup(data);
    }

    @Override
    public void onRestoreFinished() {
        super.onRestoreFinished();
        deletePrefSafely(this, SettingsBackupHelper.INTERNAL_STATE_PREF);
        if (!isCloudBackupEnabled(this)) {
            File prefsDir = new File(getApplicationInfo().dataDir, "shared_prefs");
            File[] files = prefsDir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f == null || !f.isFile()) continue;
                    String name = f.getName();
                    if (!name.endsWith(".xml")) continue;
                    String prefName = name.substring(0, name.length() - 4);
                    deletePrefSafely(this, prefName);
                }
            }
        }
    }

    private static void deletePrefSafely(Context ctx, String prefName) {
        try {
            ctx.getSharedPreferences(prefName, Context.MODE_PRIVATE).edit().clear().commit();
        } catch (Exception ignored) {
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                ctx.deleteSharedPreferences(prefName);
            } catch (Exception ignored) {
            }
        }
        try {
            File prefsDir = new File(ctx.getApplicationInfo().dataDir, "shared_prefs");
            File xml = new File(prefsDir, prefName + ".xml");
            if (xml.exists()) {
                //noinspection ResultOfMethodCallIgnored
                xml.delete();
            }
            File bak = new File(prefsDir, prefName + ".xml.bak");
            if (bak.exists()) {
                //noinspection ResultOfMethodCallIgnored
                bak.delete();
            }
        } catch (Exception ignored) {
        }
    }
}
