package bd.hscsolution.student.ui;

import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import bd.hscsolution.student.HscApplication;
import bd.hscsolution.student.R;
import bd.hscsolution.student.offline.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class OfflineDownloadsFragment extends Fragment {
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private LinearLayout container;
    private TextView summary, empty;
    private ProgressBar progress;
    private String currentUserId;

    public OfflineDownloadsFragment() { super(R.layout.fragment_offline_downloads); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        container = view.findViewById(R.id.offlinePackageContainer);
        summary = view.findViewById(R.id.offlineStorageSummary);
        empty = view.findViewById(R.id.offlineEmpty);
        progress = view.findViewById(R.id.offlineProgress);
        currentUserId = ((HscApplication) requireActivity().getApplication()).container().authManager.currentUserId();
    }

    @Override public void onResume() {
        super.onResume();
        if (!isAdded()) return;
        currentUserId = ((HscApplication) requireActivity().getApplication()).container().authManager.currentUserId();
        loadPackages();
    }

    private void loadPackages() {
        progress.setVisibility(View.VISIBLE);
        var db = ((HscApplication) requireActivity().getApplication()).container().database;
        android.content.Context appContext = requireContext().getApplicationContext();
        android.app.Activity activity = requireActivity();
        io.execute(() -> {
            try {
                List<OfflineManifestEntity> packages = OfflineManager.uniqueCompleteManifests(db);
                java.util.Map<String, Boolean> integrity = new java.util.HashMap<>();
                for (OfflineManifestEntity item : packages) {
                    integrity.put(item.manifestId, OfflineManager.isManifestIntact(db, item.manifestId));
                }
                long used = OfflineManager.storageBytes(appContext);
                if (!isAdded() || activity.isFinishing()) return;
                activity.runOnUiThread(() -> {
                    if (!isAdded()) return;
                    progress.setVisibility(View.GONE);
                    summary.setText("Storage used: " + formatBytes(used) + " • " + packages.size() + " package(s)");
                    container.removeAllViews();
                    empty.setVisibility(packages.isEmpty() ? View.VISIBLE : View.GONE);
                    for (OfflineManifestEntity item : packages)
                        addPackageRow(item, Boolean.TRUE.equals(integrity.get(item.manifestId)));
                });
            } catch (Exception failure) {
                if (isAdded() && !activity.isFinishing()) activity.runOnUiThread(() -> {
                    if (!isAdded()) return;
                    progress.setVisibility(View.GONE);
                    ErrorDialog.show(this, bd.hscsolution.student.network.UserFacingError.message(failure), this::loadPackages);
                });
            }
        });
    }

    private void addPackageRow(OfflineManifestEntity item, boolean intact) {
        View card = getLayoutInflater().inflate(R.layout.item_offline_package, container, false);
        container.addView(card);

        TextView title = card.findViewById(R.id.offlineTitle);
        title.setText(item.scopeTitle == null || item.scopeTitle.isBlank()
                ? ("BOOK".equals(item.scopeType) ? "Downloaded book" : "Downloaded chapter")
                : item.scopeTitle);

        boolean expired = OfflineManager.isAccessExpired(item);
        boolean unverified = OfflineManager.isAccessUnverified(item, currentUserId);
        TextView tag = card.findViewById(R.id.offlineStatusTag);
        if (!intact) {
            tag.setText(R.string.offline_needs_redownload);
            tag.setBackgroundResource(R.drawable.bg_tag_accent);
            tag.setTextColor(requireContext().getColor(R.color.on_accent_container));
        } else if (expired) {
            tag.setText(R.string.offline_expired);
            tag.setBackgroundResource(R.drawable.bg_tag_accent);
            tag.setTextColor(requireContext().getColor(R.color.on_accent_container));
        } else if (unverified) {
            tag.setText("Verify access online");
            tag.setBackgroundResource(R.drawable.bg_tag_accent);
            tag.setTextColor(requireContext().getColor(R.color.on_accent_container));
        } else {
            tag.setText(R.string.offline_ready);
            tag.setBackgroundResource(R.drawable.bg_tag_success);
            tag.setTextColor(requireContext().getColor(R.color.success));
        }

        TextView meta = card.findViewById(R.id.offlineMeta);
        meta.setText((item.scopeType == null ? "CONTENT" : item.scopeType)
                + " • " + (item.languageCode == null ? "bn" : item.languageCode)
                + " • " + formatBytes(item.totalBytes)
                + " • v" + item.versionNo
                + (!item.entitlementRequired ? " • free content access"
                    : item.accessUntil == null ? " • access expiry not verified" : " • access until " + formatDate(item.accessUntil)));

        Button open = card.findViewById(R.id.offlineOpen);
        open.setText(intact ? getString(R.string.offline_open) : getString(R.string.offline_unavailable));
        open.setEnabled(intact);
        Button delete = card.findViewById(R.id.offlineDelete);
        Button refresh = card.findViewById(R.id.offlineRefresh);
        boolean needsRefresh = intact && (expired || unverified);
        refresh.setVisibility(needsRefresh || !intact ? View.VISIBLE : View.GONE);
        refresh.setText(intact ? getString(R.string.offline_access_refresh) : "Download again");

        open.setOnClickListener(v -> {
            if (expired) {
                showAccessExpiredDialog(item);
                return;
            }
            if (unverified) {
                showAccessUnverifiedDialog(item);
                return;
            }
            Bundle args = new Bundle();
            args.putString("offlineManifestId", item.manifestId);
            args.putString("chapterName", title.getText().toString());
            args.putString("language", item.languageCode == null ? "bn" : item.languageCode);
            Navigation.findNavController(v).navigate(R.id.action_offline_downloads_to_questions, args);
        });
        refresh.setOnClickListener(v -> refreshPackage(item));
        delete.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
                .setTitle("Delete offline package?")
                .setMessage("This removes the local content for " + title.getText() + ".")
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Delete", (dialog, which) -> {
                    android.content.Context appContext = requireContext().getApplicationContext();
                    android.app.Activity activity = requireActivity();
                    io.execute(() -> {
                        try {
                            OfflineManager.deleteManifest(appContext, item.manifestId);
                            if (isAdded() && !activity.isFinishing()) activity.runOnUiThread(this::loadPackages);
                        } catch (Exception failure) {
                            if (isAdded() && !activity.isFinishing()) activity.runOnUiThread(() ->
                                    ErrorDialog.show(this, bd.hscsolution.student.network.UserFacingError.message(failure)));
                        }
                    });
                }).show());
    }

    private void showAccessExpiredDialog(OfflineManifestEntity item) {
        if (!isAdded()) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Offline access expired")
                .setMessage("The access period for this chapter or book has ended. Your downloaded files are still saved on this device, but they are locked. If you believe your access should be active, contact support through Profile → Help & Support.")
                .setPositiveButton("OK", null)
                .show();
    }

    private void showAccessUnverifiedDialog(OfflineManifestEntity item) {
        if (!isAdded()) return;
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Verify offline access")
                .setMessage("This download is not verified for the currently signed-in account, or its expiry information is missing. Connect to the internet and refresh access before opening it. Your downloaded files will not be deleted.")
                .setNegativeButton("Not now", null)
                .setPositiveButton("Refresh access", (dialog, which) -> refreshPackage(item))
                .show();
    }

    private void refreshPackage(OfflineManifestEntity item) {
        if (!isAdded()) return;
        java.util.UUID workId;
        try {
            workId = "BOOK".equalsIgnoreCase(item.scopeType)
                    ? WorkScheduler.downloadBook(requireContext(), item.scopeId, item.languageCode)
                    : WorkScheduler.downloadChapter(requireContext(), item.scopeId, item.languageCode);
        } catch (Exception failure) {
            ErrorDialog.show(this, bd.hscsolution.student.network.UserFacingError.message(failure), () -> refreshPackage(item));
            return;
        }
        WorkManager.getInstance(requireContext()).getWorkInfoByIdLiveData(workId)
                .observe(getViewLifecycleOwner(), info -> {
                    if (info == null || !isAdded()) return;
                    if (info.getState() == WorkInfo.State.SUCCEEDED) {
                        loadPackages();
                    } else if (info.getState() == WorkInfo.State.FAILED) {
                        String failure = info.getOutputData().getString(ManifestDownloadWorker.KEY_ERROR);
                        String message = failure == null || failure.isBlank()
                                ? "Access could not be refreshed. Check your connection and active plan, then try again."
                                : failure;
                        if (message.toLowerCase(Locale.ROOT).contains("active entitlement")
                                || message.toLowerCase(Locale.ROOT).contains("expired")) {
                            new MaterialAlertDialogBuilder(requireContext())
                                    .setTitle("Access unavailable")
                                    .setMessage("Your account does not currently have verified access to this content. If you believe this is incorrect, contact support through Profile → Help & Support.")
                                    .setPositiveButton("OK", null)
                                    .show();
                        } else ErrorDialog.show(this, message, () -> refreshPackage(item));
                    }
                });
    }

    private String formatDate(String raw) {
        try {
            return java.time.OffsetDateTime.parse(raw).toLocalDateTime()
                    .format(java.time.format.DateTimeFormatter.ofPattern("dd MMM yyyy, hh:mm a", Locale.getDefault()));
        } catch (Exception ignored) { return raw; }
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        if (bytes < 1024L * 1024L * 1024L) return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format(Locale.US, "%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }

    @Override public void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }
}
