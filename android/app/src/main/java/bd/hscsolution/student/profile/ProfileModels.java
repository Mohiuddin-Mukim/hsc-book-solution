package bd.hscsolution.student.profile;

import java.util.List;

public final class ProfileModels {
    private ProfileModels() {
    }

    public record ProfileResponse(String id, String email, String displayName, String phone,
                                  String bio, String avatarUrl, String status,
                                  String preferredVersion, String createdAt, String activePlan,
                                  String planStatus, String planExpiresAt,
                                  List<BookmarkItem> recentBookmarks,
                                  List<TransactionItem> transactions, SecurityInfo security) {
    }

    public record BookmarkItem(String id, String questionId, String title, String subject,
                               String chapter, String questionType, String difficulty, String note,
                               String sourceLabel, Short sourceYear,
                               String createdAt, String updatedAt) {
    }

    public record TransactionItem(String id, String referenceCode, String planName,
                                  long amountMinor, String currency, String status,
                                  String paymentMethod, String transactionId, String appliedAt,
                                  String reviewedAt, String rejectionReason,
                                  String entitlementStatus, String expiresAt, String source) {
    }

    public record SecurityInfo(boolean emailVerified, int activeDevices, String lastDeviceSeenAt) {
    }

    public record UpdateRequest(String displayName, String phone, String bio,
                                String preferredVersion) {
    }

    public record PasswordChangeRequest(String currentPassword, String newPassword) {
    }

    public record NoteRequest(String note) {
    }
}
