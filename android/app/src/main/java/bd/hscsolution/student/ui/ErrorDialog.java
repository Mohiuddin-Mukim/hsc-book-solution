package bd.hscsolution.student.ui;

import androidx.fragment.app.Fragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import bd.hscsolution.student.R;
import bd.hscsolution.student.network.UserFacingError;

/** A consistent, accessible dialog for recoverable student-facing errors. */
public final class ErrorDialog {
    private ErrorDialog() {}

    public static void show(Fragment fragment, String message) {
        show(fragment, message, null);
    }

    public static void show(Fragment fragment, String message, Runnable retry) {
        if (fragment == null || !fragment.isAdded() || fragment.getContext() == null) return;
        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(fragment.requireContext())
                .setTitle(R.string.error_title)
                .setMessage(UserFacingError.message(new IllegalStateException(message)))
                .setPositiveButton(R.string.ok, null);
        if (retry != null) dialog.setNegativeButton(R.string.retry, (d, which) -> retry.run());
        dialog.show();
    }
}
