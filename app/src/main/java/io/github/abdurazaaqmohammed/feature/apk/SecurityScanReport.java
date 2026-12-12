package io.github.abdurazaaqmohammed.feature.apk;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Pre-install risk report for a single APK, built from signals the codebase
 * already computes: signature status (ApkSignatureInfo), signer relation to
 * the installed app (ApkInstallAnalysis), packer/protection detection
 * (ApkProtectionDetector) and permission risk counts (ApkPermissionAnalyzer).
 *
 * <p>Pure data in, pure data out: no Android types, no I/O, fully
 * JVM-testable. The score is deliberately simple and explainable - every
 * point comes from one rule listed in warnings, so the dialog can show why
 * a rating was given instead of a bare number.
 */
public final class SecurityScanReport {

    public enum Level { LOW, MEDIUM, HIGH }

    public static final int SCORE_HIGH = 50;
    public static final int SCORE_MEDIUM = 20;

    static final int PENALTY_NOT_SIGNED = 50;
    static final int PENALTY_INVALID_SIGNATURE = 55;
    static final int PENALTY_UNKNOWN_SIGNATURE = 10;
    static final int PENALTY_DIFFERENT_SIGNER = 30;
    static final int PENALTY_PROTECTED = 20;
    static final int PENALTY_PER_HIGH_PERMISSION = 10;
    static final int PENALTY_PER_MEDIUM_PERMISSION = 3;
    static final int CAP_HIGH_PERMISSIONS = 30;
    static final int CAP_MEDIUM_PERMISSIONS = 9;

    public final Level level;
    public final int score;
    public final List<String> warnings;

    private SecurityScanReport(Level level, int score, List<String> warnings) {
        this.level = level;
        this.score = score;
        this.warnings = Collections.unmodifiableList(warnings);
    }

    public static SecurityScanReport build(int signatureStatus, int signerRelation,
                                           List<String> protections,
                                           int highRiskPermissions,
                                           int mediumRiskPermissions) {
        int score = 0;
        List<String> warnings = new ArrayList<>();

        if (signatureStatus == ApkSignatureInfo.STATUS_NOT_SIGNED) {
            score += PENALTY_NOT_SIGNED;
            warnings.add("APK is not signed");
        } else if (signatureStatus == ApkSignatureInfo.STATUS_INVALID) {
            score += PENALTY_INVALID_SIGNATURE;
            warnings.add("APK signature is invalid");
        } else if (signatureStatus == ApkSignatureInfo.STATUS_UNKNOWN) {
            score += PENALTY_UNKNOWN_SIGNATURE;
            warnings.add("Signature could not be verified");
        }

        if (signerRelation == ApkInstallAnalysis.SIGNER_DIFFERENT) {
            score += PENALTY_DIFFERENT_SIGNER;
            warnings.add("Signed by a different key than the installed version");
        }

        if (protections != null && !protections.isEmpty()) {
            score += PENALTY_PROTECTED;
            warnings.add("Packer or protection detected: "
                    + joinNames(protections));
        }

        if (highRiskPermissions > 0) {
            int penalty = Math.min(highRiskPermissions * PENALTY_PER_HIGH_PERMISSION,
                    CAP_HIGH_PERMISSIONS);
            score += penalty;
            warnings.add(highRiskPermissions + " high-risk permission"
                    + (highRiskPermissions == 1 ? "" : "s"));
        }
        if (mediumRiskPermissions > 0) {
            int penalty = Math.min(mediumRiskPermissions * PENALTY_PER_MEDIUM_PERMISSION,
                    CAP_MEDIUM_PERMISSIONS);
            score += penalty;
            warnings.add(mediumRiskPermissions + " medium-risk permission"
                    + (mediumRiskPermissions == 1 ? "" : "s"));
        }

        Level level = score >= SCORE_HIGH ? Level.HIGH
                : score >= SCORE_MEDIUM ? Level.MEDIUM : Level.LOW;
        return new SecurityScanReport(level, score, warnings);
    }

    private static String joinNames(List<String> names) {
        if (names.size() == 1) return names.get(0);
        return names.get(0) + " +"
                + (names.size() - 1) + " more";
    }
}
