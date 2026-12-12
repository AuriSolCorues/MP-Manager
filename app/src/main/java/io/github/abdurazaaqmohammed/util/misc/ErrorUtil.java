package io.github.abdurazaaqmohammed.util.misc;

import static io.github.abdurazaaqmohammed.util.io.FileUtils.doesNotHaveStoragePerm;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Build;
import android.os.TransactionTooLargeException;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.widget.TextView;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.FileNotFoundException;
import java.io.InterruptedIOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.security.GeneralSecurityException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.zip.DataFormatException;
import java.util.zip.ZipException;

import javax.net.ssl.SSLException;

import io.github.abdurazaaqmohammed.MPManager.R;
import io.github.abdurazaaqmohammed.data.prefs.WorkingModePrefs;
import io.github.abdurazaaqmohammed.ui.common.base.BaseDialog;
import io.github.abdurazaaqmohammed.ui.common.util.AppFont;
import io.github.abdurazaaqmohammed.ui.common.util.DialogUtil;
import io.github.abdurazaaqmohammed.util.io.TransferCancelledException;
import io.github.codehasan.colorpicker.extensions.Extensions;

public class ErrorUtil {
    private static final int MAX_CLIPBOARD_CHARS = 65536;
    private static final int MAX_CAUSE_DEPTH = 16;

    private enum ErrorKind {
        PERMISSION(R.string.err_title_permission, R.string.err_summary_permission),
        NO_SPACE(R.string.err_title_no_space, R.string.err_summary_no_space),
        NOT_FOUND(R.string.err_title_not_found, R.string.err_summary_not_found),
        PATH_ISSUE(R.string.err_title_path_issue, R.string.err_summary_path_issue),
        ARCHIVE_FORMAT(R.string.err_title_archive_format, R.string.err_summary_archive_format),
        NETWORK(R.string.err_title_network, R.string.err_summary_network),
        MEMORY(R.string.err_title_memory, R.string.err_summary_memory),
        NO_APP(R.string.err_title_no_app, R.string.err_summary_no_app),
        CANCELLED(R.string.err_title_cancelled, R.string.err_summary_cancelled),
        GENERIC(R.string.err_title_generic, R.string.err_summary_generic);

        @StringRes final int titleRes;
        @StringRes final int summaryRes;

        ErrorKind(@StringRes int titleRes, @StringRes int summaryRes) {
            this.titleRes = titleRes;
            this.summaryRes = summaryRes;
        }
    }

    private final Activity context;

    public ErrorUtil(Activity c) {
        this.context = c;
    }

    private void copyText(CharSequence text) {
        if (text == null) return;
        ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm == null) return;
        CharSequence toCopy = text.length() > MAX_CLIPBOARD_CHARS ? text.subSequence(0, MAX_CLIPBOARD_CHARS) : text;
        try {
            cm.setPrimaryClip(ClipData.newPlainText("log", toCopy));
            Extensions.showMessage(context, context.getString(R.string.copied));
        } catch (RuntimeException ignored) {
        }
    }

    public void showError(String s) {
        if (s == null || s.trim().isEmpty()) {
            StringBuilder tech = new StringBuilder();
            appendEnvironment(tech);
            showFormattedDialog(ErrorKind.GENERIC, tech.toString());
            return;
        }
        ErrorKind kind = classifyText(s);
        if (kind != null || looksTechnical(s)) {
            StringBuilder tech = new StringBuilder(s.trim()).append("\n\n");
            appendEnvironment(tech);
            showFormattedDialog(kind != null ? kind : ErrorKind.GENERIC, tech.toString());
            return;
        }
        showDialog(R.string.error, s);
    }

    public void showError(Throwable e) {
        if (e != null) {
            try {
                AppLogs.writeCrash(e, context);
            } catch (Exception ignored) {
            }
        }
        ErrorKind kind = e == null ? ErrorKind.GENERIC : classify(e);
        showFormattedDialog(kind, buildTechnicalDetails(e));
    }

    private void showFormattedDialog(ErrorKind kind, String technicalDetails) {
        String body = context.getString(kind.summaryRes)
                + "\n\n"
                + context.getString(R.string.err_technical_divider)
                + "\n"
                + technicalDetails;
        showDialog(kind.titleRes, body);
    }

    private void showDialog(@StringRes int titleRes, String body) {
        MaterialAlertDialogBuilder b = BaseDialog.builder(context)
                .setTitle(titleRes)
                .setMessage(body)
                .setPositiveButton(android.R.string.ok, null)
                .setNeutralButton(R.string.copy_log, (dialog, which) -> copyText(body));
        AppExecutors.runOnUiIfAlive(context, () -> applyDialogChrome(DialogUtil.showHorizontal(b)));
    }

    private static void applyDialogChrome(AlertDialog dialog) {
        if (dialog == null) return;
        AppFont.applyTo(dialog.findViewById(androidx.appcompat.R.id.alertTitle));
        TextView message = dialog.findViewById(android.R.id.message);
        if (message != null) message.setTextIsSelectable(true);
        AppFont.applyTo(message);
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_POSITIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEGATIVE));
        AppFont.applyTo(dialog.getButton(AlertDialog.BUTTON_NEUTRAL));
    }

    private String buildTechnicalDetails(Throwable e) {
        StringBuilder sb = new StringBuilder();
        if (e == null) {
            sb.append("Exception: <null>\n");
        } else {
            StringWriter sw = new StringWriter();
            PrintWriter pw = new PrintWriter(sw);
            e.printStackTrace(pw);
            pw.flush();
            sb.append(sw);
            if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                sb.append('\n');
            }
        }
        sb.append('\n');
        appendEnvironment(sb);
        return sb.toString();
    }

    private void appendEnvironment(StringBuilder sb) {
        String currentVer = "1.0";
        try {
            String name = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
            if (name != null) currentVer = name;
        } catch (Exception ignored) {
        }
        String modeLabel = "Unknown";
        try {
            modeLabel = WorkingModePrefs.get(context).label;
        } catch (Exception ignored) {
        }
        sb.append("MP Manager v").append(currentVer).append('\n')
                .append("Android ").append(Build.VERSION.RELEASE)
                .append(" (SDK ").append(Build.VERSION.SDK_INT).append(")\n")
                .append("Device: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
                .append("Mode: ").append(modeLabel).append('\n')
                .append("Storage permission granted: ").append(!doesNotHaveStoragePerm(context));
    }

    private static ErrorKind classify(Throwable root) {
        List<Throwable> chain = new ArrayList<>();
        Set<Throwable> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        Throwable cur = root;
        while (cur != null && chain.size() < MAX_CAUSE_DEPTH && seen.add(cur)) {
            chain.add(cur);
            cur = cur.getCause();
        }
        // Inspect deepest root cause first so wrappers do not mask specific failures.
        for (int i = chain.size() - 1; i >= 0; i--) {
            ErrorKind kind = classifySingle(chain.get(i));
            if (kind != null) return kind;
        }
        return ErrorKind.GENERIC;
    }

    private static ErrorKind classifySingle(Throwable t) {
        if (t instanceof OutOfMemoryError || t instanceof TransactionTooLargeException || t instanceof NegativeArraySizeException) {
            return ErrorKind.MEMORY;
        }
        String clsName = t.getClass().getName();
        String lower = t.getMessage() == null ? "" : t.getMessage().toLowerCase(Locale.ROOT);

        if (t instanceof ActivityNotFoundException
                || "android.os.FileUriExposedException".equals(clsName)
                || lower.contains("failed to find configured root")) {
            return ErrorKind.NO_APP;
        }

        int errno = (t instanceof ErrnoException) ? ((ErrnoException) t).errno : extractErrno(lower);
        ErrorKind errnoKind = classifyErrno(errno);
        if (errnoKind != null) return errnoKind;

        // Check permission and space tokens before FileNotFoundException because Android
        // wraps EACCES/EROFS/ENOSPC inside FileNotFoundException on open().
        ErrorKind priorityKind = classifyPermissionOrSpace(lower);
        if (priorityKind != null) return priorityKind;

        if (t instanceof SecurityException || "java.nio.file.AccessDeniedException".equals(clsName)) {
            return ErrorKind.PERMISSION;
        }

        // Check network errors before InterruptedIOException since SocketTimeoutException extends it.
        if (t instanceof UnknownHostException
                || t instanceof ConnectException
                || t instanceof SocketTimeoutException
                || t instanceof SocketException
                || t instanceof SSLException
                || clsName.endsWith(".EZFtpNoInitException")
                || isNetworkMessage(lower)) {
            return ErrorKind.NETWORK;
        }

        if (TransferCancelledException.isCancellation(t)
                || t instanceof CancellationException
                || t instanceof InterruptedException
                || t instanceof InterruptedIOException) {
            return ErrorKind.CANCELLED;
        }

        if (t instanceof ZipException
                || t instanceof DataFormatException
                || t instanceof GeneralSecurityException
                || clsName.endsWith(".CertException")
                || clsName.endsWith(".CertParseError")
                || clsName.endsWith(".ParsingException")
                || isArchiveMessage(lower)) {
            return ErrorKind.ARCHIVE_FORMAT;
        }

        if (isPathIssueMessage(lower)) {
            return ErrorKind.PATH_ISSUE;
        }

        if (t instanceof FileNotFoundException
                || "java.nio.file.NoSuchFileException".equals(clsName)
                || isNotFoundMessage(lower)) {
            return ErrorKind.NOT_FOUND;
        }

        return null;
    }

    private static ErrorKind classifyText(String text) {
        String lower = text.toLowerCase(Locale.ROOT);
        ErrorKind errnoKind = classifyErrno(extractErrno(lower));
        if (errnoKind != null) return errnoKind;

        ErrorKind priorityKind = classifyPermissionOrSpace(lower);
        if (priorityKind != null) return priorityKind;

        if (lower.contains("outofmemoryerror") || lower.contains("transactiontoolargeexception")) {
            return ErrorKind.MEMORY;
        }
        if (lower.contains("failed to find configured root")
                || lower.contains("activitynotfoundexception")
                || lower.contains("fileuriexposedexception")) {
            return ErrorKind.NO_APP;
        }
        if (isNetworkMessage(lower)) return ErrorKind.NETWORK;
        if (isArchiveMessage(lower)) return ErrorKind.ARCHIVE_FORMAT;
        if (isPathIssueMessage(lower)) return ErrorKind.PATH_ISSUE;
        if (isNotFoundMessage(lower)) return ErrorKind.NOT_FOUND;
        return null;
    }

    private static boolean looksTechnical(String s) {
        return s.contains("Exception")
                || s.contains("Error:")
                || s.contains("errno=")
                || s.contains("\tat ")
                || s.contains("Caused by:");
    }

    private static int extractErrno(String lowerMsg) {
        int idx = lowerMsg.indexOf("errno=");
        if (idx < 0) return -1;
        int i = idx + 6;
        int val = 0;
        boolean hasDigit = false;
        while (i < lowerMsg.length()) {
            char ch = lowerMsg.charAt(i);
            if (ch < '0' || ch > '9') break;
            hasDigit = true;
            val = val * 10 + (ch - '0');
            if (val > 10000) return -1;
            i++;
        }
        return hasDigit ? val : -1;
    }

    private static ErrorKind classifyErrno(int errno) {
        if (errno <= 0) return null;
        if (errno == OsConstants.EACCES || errno == OsConstants.EPERM || errno == OsConstants.EROFS) {
            return ErrorKind.PERMISSION;
        }
        if (errno == OsConstants.ENOSPC || errno == OsConstants.EDQUOT) {
            return ErrorKind.NO_SPACE;
        }
        if (errno == OsConstants.ELOOP
                || errno == OsConstants.ENAMETOOLONG
                || errno == OsConstants.EINVAL
                || errno == OsConstants.EBUSY
                || errno == OsConstants.EXDEV
                || errno == OsConstants.ENOTEMPTY
                || errno == OsConstants.EISDIR
                || errno == OsConstants.ENOTDIR) {
            return ErrorKind.PATH_ISSUE;
        }
        if (errno == OsConstants.ENOENT) {
            return ErrorKind.NOT_FOUND;
        }
        return null;
    }

    private static ErrorKind classifyPermissionOrSpace(String lower) {
        if (lower.contains("permission denied")
                || lower.contains("operation not permitted")
                || lower.contains("access denied")
                || lower.contains("read-only file system")
                || lower.contains("eacces")
                || lower.contains("eperm")
                || lower.contains("erofs")) {
            return ErrorKind.PERMISSION;
        }
        if (lower.contains("no space left")
                || lower.contains("enospc")
                || lower.contains("disk quota exceeded")
                || lower.contains("not enough space")) {
            return ErrorKind.NO_SPACE;
        }
        return null;
    }

    private static boolean isNetworkMessage(String lower) {
        return lower.contains("timed out")
                || lower.contains("connection refused")
                || lower.contains("connection reset")
                || lower.contains("unable to resolve host")
                || lower.contains("authentication failed")
                || lower.contains("auth fail")
                || lower.contains("login failed");
    }

    private static boolean isArchiveMessage(String lower) {
        return lower.contains("wrong password")
                || lower.contains("bad decrypt")
                || lower.contains("not a zip")
                || lower.contains("unexpected end of zlib")
                || lower.contains("invalid cen")
                || lower.contains("invalid loc")
                || lower.contains("corrupt");
    }

    private static boolean isPathIssueMessage(String lower) {
        return lower.contains("too many levels of symbolic links")
                || lower.contains("eloop")
                || lower.contains("file name too long")
                || lower.contains("directory not empty")
                || lower.contains("device or resource busy")
                || lower.contains("is a directory")
                || lower.contains("not a directory");
    }

    private static boolean isNotFoundMessage(String lower) {
        return lower.contains("no such file")
                || lower.contains("enoent")
                || lower.contains("does not exist");
    }
}
