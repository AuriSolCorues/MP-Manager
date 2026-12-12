package io.github.abdurazaaqmohammed.feature.apk;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class SecurityScanReportTest {

    private static final int OK_SIG = ApkSignatureInfo.STATUS_VERIFIED;
    private static final int NO_SIG = ApkSignatureInfo.STATUS_NOT_SIGNED;
    private static final int BAD_SIG = ApkSignatureInfo.STATUS_INVALID;
    private static final int UNKNOWN_SIG = ApkSignatureInfo.STATUS_UNKNOWN;
    private static final int SAME_SIGNER = ApkInstallAnalysis.SIGNER_SAME;
    private static final int OTHER_SIGNER = ApkInstallAnalysis.SIGNER_DIFFERENT;
    private static final List<String> NO_PROTECTION = Collections.emptyList();

    @Test
    public void cleanApkStaysLow() {
        SecurityScanReport r = SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 0, 0);
        assertEquals(SecurityScanReport.Level.LOW, r.level);
        assertEquals(0, r.score);
        assertTrue(r.warnings.isEmpty());
    }

    @Test
    public void unsignedApkIsHigh() {
        SecurityScanReport r = SecurityScanReport.build(
                NO_SIG, SAME_SIGNER, NO_PROTECTION, 0, 0);
        assertEquals(SecurityScanReport.Level.HIGH, r.level);
        assertEquals(SecurityScanReport.PENALTY_NOT_SIGNED, r.score);
        assertEquals(1, r.warnings.size());
    }

    @Test
    public void invalidSignatureOutweighsUnsigned() {
        SecurityScanReport r = SecurityScanReport.build(
                BAD_SIG, SAME_SIGNER, NO_PROTECTION, 0, 0);
        assertEquals(SecurityScanReport.Level.HIGH, r.level);
        assertEquals(SecurityScanReport.PENALTY_INVALID_SIGNATURE, r.score);
    }

    @Test
    public void unverifiableSignatureAloneStaysLow() {
        SecurityScanReport r = SecurityScanReport.build(
                UNKNOWN_SIG, SAME_SIGNER, NO_PROTECTION, 0, 0);
        assertEquals(SecurityScanReport.Level.LOW, r.level);
        assertEquals(SecurityScanReport.PENALTY_UNKNOWN_SIGNATURE, r.score);
    }

    @Test
    public void differentSignerAloneStaysMedium() {
        SecurityScanReport r = SecurityScanReport.build(
                OK_SIG, OTHER_SIGNER, NO_PROTECTION, 0, 0);
        assertEquals(SecurityScanReport.Level.MEDIUM, r.level);
        assertEquals(SecurityScanReport.PENALTY_DIFFERENT_SIGNER, r.score);
    }

    @Test
    public void differentSignerWithUnsignedApkIsHigh() {
        SecurityScanReport r = SecurityScanReport.build(
                NO_SIG, OTHER_SIGNER, NO_PROTECTION, 0, 0);
        assertEquals(SecurityScanReport.Level.HIGH, r.level);
    }

    @Test
    public void protectionAddsWarning() {
        SecurityScanReport r = SecurityScanReport.build(
                OK_SIG, SAME_SIGNER,
                Collections.singletonList("360 jiagu"), 0, 0);
        assertEquals(SecurityScanReport.Level.MEDIUM, r.level);
        assertEquals(SecurityScanReport.PENALTY_PROTECTED, r.score);
        assertTrue(r.warnings.get(0).startsWith("Packer or protection detected"));
    }

    @Test
    public void highPermissionsCapApplies() {
        SecurityScanReport capped = SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 5, 0);
        assertEquals(SecurityScanReport.CAP_HIGH_PERMISSIONS, capped.score);
        assertEquals(SecurityScanReport.Level.MEDIUM, capped.level);

        SecurityScanReport belowCap = SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 2, 0);
        assertEquals(2 * SecurityScanReport.PENALTY_PER_HIGH_PERMISSION,
                belowCap.score);
    }

    @Test
    public void mediumPermissionsCapApplies() {
        SecurityScanReport capped = SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 0, 7);
        assertEquals(SecurityScanReport.CAP_MEDIUM_PERMISSIONS, capped.score);
        assertEquals(SecurityScanReport.Level.LOW, capped.level);
    }

    @Test
    public void singularWarningText() {
        SecurityScanReport one = SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 1, 0);
        assertEquals("1 high-risk permission", one.warnings.get(0));
        SecurityScanReport many = SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, NO_PROTECTION, 3, 0);
        assertEquals("3 high-risk permissions", many.warnings.get(0));
    }

    @Test
    public void warningsFollowSignatureSignerProtectionPermissionOrder() {
        SecurityScanReport r = SecurityScanReport.build(
                NO_SIG, OTHER_SIGNER, Arrays.asList("packer"), 2, 1);
        assertEquals(5, r.warnings.size());
        assertTrue(r.warnings.get(0).contains("not signed"));
        assertTrue(r.warnings.get(1).contains("different key"));
        assertTrue(r.warnings.get(2).startsWith("Packer"));
        assertTrue(r.warnings.get(3).contains("high-risk"));
        assertTrue(r.warnings.get(4).contains("medium-risk"));
        assertEquals(SecurityScanReport.PENALTY_NOT_SIGNED
                        + SecurityScanReport.PENALTY_DIFFERENT_SIGNER
                        + SecurityScanReport.PENALTY_PROTECTED
                        + 2 * SecurityScanReport.PENALTY_PER_HIGH_PERMISSION
                        + SecurityScanReport.PENALTY_PER_MEDIUM_PERMISSION,
                r.score);
        assertEquals(SecurityScanReport.Level.HIGH, r.level);
    }

    @Test
    public void nullProtectionListTreatedAsNone() {
        SecurityScanReport r = SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, null, 0, 0);
        assertEquals(SecurityScanReport.Level.LOW, r.level);
        assertEquals(0, r.score);
    }

    @Test
    public void multipleProtectionsSummarizedWithCount() {
        SecurityScanReport r = SecurityScanReport.build(
                OK_SIG, SAME_SIGNER,
                Arrays.asList("jiagu", "dexguard", "bangcle"), 0, 0);
        assertEquals(1, r.warnings.size());
        assertTrue(r.warnings.get(0).contains("+2 more"));
    }

    @Test
    public void scoreBoundariesMatchLevelThresholds() {
        // 50 (unsigned) is exactly the HIGH threshold
        SecurityScanReport r = SecurityScanReport.build(
                NO_SIG, SAME_SIGNER, NO_PROTECTION, 0, 0);
        assertEquals(SecurityScanReport.SCORE_HIGH, r.score);
        assertEquals(SecurityScanReport.Level.HIGH, r.level);
        // 20 (protection) is exactly the MEDIUM threshold
        SecurityScanReport boundary = SecurityScanReport.build(
                OK_SIG, SAME_SIGNER, Collections.singletonList("packer"), 0, 0);
        assertEquals(SecurityScanReport.SCORE_MEDIUM, boundary.score);
        assertEquals(SecurityScanReport.Level.MEDIUM, boundary.level);
    }
}
