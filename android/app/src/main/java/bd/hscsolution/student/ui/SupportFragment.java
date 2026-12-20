package bd.hscsolution.student.ui;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import bd.hscsolution.student.R;
import com.google.android.material.button.MaterialButton;

/** Support and legal destinations are supplied through verified string resources. */
public final class SupportFragment extends Fragment {
    public SupportFragment() { super(R.layout.fragment_support); }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        String email = configured(R.string.support_email);
        String whatsapp = configured(R.string.support_whatsapp_group_url);
        String facebook = configured(R.string.support_facebook_page_url);
        String website = configured(R.string.support_website_url);
        String privacy = configured(R.string.privacy_policy_url);
        String terms = configured(R.string.terms_url);

        bind(view, R.id.supportEmail, email, value -> {
            Intent intent = new Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", value, null));
            intent.putExtra(Intent.EXTRA_SUBJECT, "HSC Student App support");
            launch(intent);
        });
        bind(view, R.id.supportWhatsapp, whatsapp, value -> openWeb(value));
        bind(view, R.id.supportFacebook, facebook, value -> openWeb(value));
        bind(view, R.id.supportWebsite, website, value -> openWeb(value));
        bind(view, R.id.privacyPolicy, privacy, value -> openWeb(value));
        bind(view, R.id.termsOfService, terms, value -> openWeb(value));

        boolean any = !email.isBlank() || !whatsapp.isBlank() || !facebook.isBlank()
                || !website.isBlank() || !privacy.isBlank() || !terms.isBlank();
        view.findViewById(R.id.supportNotConfigured).setVisibility(any ? View.GONE : View.VISIBLE);
    }

    private String configured(int resource) {
        String value = getString(resource);
        return value == null ? "" : value.trim();
    }

    private interface Action { void run(String value); }

    private void bind(View root, int id, String value, Action action) {
        MaterialButton button = root.findViewById(id);
        if (value.isBlank()) {
            button.setVisibility(View.GONE);
            return;
        }
        button.setVisibility(View.VISIBLE);
        button.setOnClickListener(v -> action.run(value));
    }

    private void openWeb(String raw) {
        Uri uri = Uri.parse(raw);
        if (!("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                || uri.getHost() == null) {
            ErrorDialog.show(this, "This support link is not configured correctly.");
            return;
        }
        launch(new Intent(Intent.ACTION_VIEW, uri));
    }

    private void launch(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException failure) {
            ErrorDialog.show(this, "No compatible app is available to open this support destination.");
        }
    }
}
