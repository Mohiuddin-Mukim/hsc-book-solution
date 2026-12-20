package bd.hscsolution.student.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import bd.hscsolution.student.HscApplication;
import bd.hscsolution.student.R;
import bd.hscsolution.student.auth.AuthViewModel;
import bd.hscsolution.student.auth.AuthViewModelFactory;
import bd.hscsolution.student.profile.ProfileModels;
import bd.hscsolution.student.profile.ProfileViewModel;
import bd.hscsolution.student.profile.ProfileViewModelFactory;
import bd.hscsolution.student.theme.ThemeManager;
import com.google.android.material.button.MaterialButtonToggleGroup;
import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Profile tab = account hub. Navigation actions/arguments are unchanged; logout and theme moved here. */
public final class ProfileFragment extends Fragment {
    private ProfileViewModel vm;
    private EditText phone, bio;
    private Spinner version;
    private LinearLayout body;
    private TextView error;

    public ProfileFragment() { super(R.layout.fragment_profile); }

    @Override public void onViewCreated(@NonNull View v, @Nullable Bundle b) {
        super.onViewCreated(v, b);
        var c = ((HscApplication) requireActivity().getApplication()).container();
        vm = new ViewModelProvider(this, new ProfileViewModelFactory(c.profileRepository)).get(ProfileViewModel.class);
        AuthViewModel authVm = new ViewModelProvider(requireActivity(),
                new AuthViewModelFactory(c.authRepository)).get(AuthViewModel.class);

        body = v.findViewById(R.id.profileBody);
        error = v.findViewById(R.id.error);
        phone = v.findViewById(R.id.phone);
        bio = v.findViewById(R.id.bio);
        version = v.findViewById(R.id.version);
        version.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item,
                new String[]{"BANGLA_VERSION", "ENGLISH_VERSION"}));

        v.findViewById(R.id.saveProfile).setOnClickListener(x -> vm.update(new ProfileModels.UpdateRequest(
                ((TextView) v.findViewById(R.id.name)).getText().toString(),
                phone.getText().toString(), bio.getText().toString(), version.getSelectedItem().toString())));
        v.findViewById(R.id.devices).setOnClickListener(x -> Navigation.findNavController(v).navigate(R.id.action_profile_to_devices));
        v.findViewById(R.id.allTransactions).setOnClickListener(x -> Navigation.findNavController(v).navigate(R.id.action_profile_to_transactions));
        v.findViewById(R.id.bookmarks).setOnClickListener(x -> Navigation.findNavController(v).navigate(R.id.action_profile_to_bookmarks));
        v.findViewById(R.id.supportCenter).setOnClickListener(x ->
                Navigation.findNavController(v).navigate(R.id.action_profile_to_support));
        v.findViewById(R.id.password).setOnClickListener(x -> passwordDialog());
        v.findViewById(R.id.avatar).setOnClickListener(x -> pickImage());
        v.findViewById(R.id.logoutButton).setOnClickListener(x -> new AlertDialog.Builder(requireContext())
                .setTitle(R.string.logout_confirm_title)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.logout_button, (d, w) -> authVm.logout())
                .show());

        setupThemeToggle(v);

        vm.state().observe(getViewLifecycleOwner(), s -> {
            if (s instanceof ProfileViewModel.Loading) {
                body.setVisibility(View.GONE);
                v.findViewById(R.id.progress).setVisibility(View.VISIBLE);
            } else {
                v.findViewById(R.id.progress).setVisibility(View.GONE);
                body.setVisibility(View.VISIBLE);
            }
            if (s instanceof ProfileViewModel.Error e) {
                error.setText(e.message());
                error.setVisibility(View.VISIBLE);
                ErrorDialog.show(this, e.message(), vm::load);
            } else error.setVisibility(View.GONE);
            if (s instanceof ProfileViewModel.Avatar a && a.bytes() != null) {
                v.findViewById(R.id.avatar).setTag(a.bytes());
                ((ImageView) v.findViewById(R.id.avatar)).setImageBitmap(BitmapFactory.decodeByteArray(a.bytes(), 0, a.bytes().length));
            }
            if (s instanceof ProfileViewModel.Ready r) render(v, r.data());
        });
        vm.load();
        vm.loadAvatar();
    }

    private void setupThemeToggle(View v) {
        MaterialButtonToggleGroup g = v.findViewById(R.id.themeToggleGroup);
        String cur = ThemeManager.get(requireContext());
        g.check(ThemeManager.DARK.equals(cur) ? R.id.themeDark : ThemeManager.LIGHT.equals(cur) ? R.id.themeLight : R.id.themeSystem);
        g.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) return;
            String next = id == R.id.themeDark ? ThemeManager.DARK : id == R.id.themeLight ? ThemeManager.LIGHT : ThemeManager.SYSTEM;
            if (!next.equals(ThemeManager.get(requireContext()))) ThemeManager.set(requireContext(), next);
        });
    }

    private void render(View v, ProfileModels.ProfileResponse p) {
        ((TextView) v.findViewById(R.id.headerName)).setText(p.displayName());
        ((EditText) v.findViewById(R.id.name)).setText(p.displayName());
        ((TextView) v.findViewById(R.id.email)).setText(p.email());
        requireContext().getSharedPreferences("ui", 0).edit().putString("display_name", p.displayName()).apply(); // Home greeting
        phone.setText(p.phone() == null ? "" : p.phone());
        bio.setText(p.bio() == null ? "" : p.bio());
        version.setSelection("ENGLISH_VERSION".equals(p.preferredVersion()) ? 1 : 0);
        requireContext().getSharedPreferences("ui", 0).edit()
                .putString("preferred_version", p.preferredVersion() == null ? "BANGLA_VERSION" : p.preferredVersion())
                .apply();
        var sec = p.security();
        ((TextView) v.findViewById(R.id.security)).setText("Email verified: " + sec.emailVerified()
                + "\nActive devices: " + sec.activeDevices() + "\nLast device seen: " + safe(sec.lastDeviceSeenAt(), "—"));

        LinearLayout bm = v.findViewById(R.id.bookmarkList);
        bm.removeAllViews();
        if (p.recentBookmarks() == null || p.recentBookmarks().isEmpty()) addText(bm, "No bookmarks yet.");
        else for (var x : p.recentBookmarks()) {
            addBookmarkRow(bm, x, q -> {
                Bundle a = new Bundle();
                a.putString("questionId", x.questionId());
                a.putString("language", "bn");
                Navigation.findNavController(v).navigate(R.id.action_profile_to_question, a);
            });
        }

        LinearLayout tx = v.findViewById(R.id.transactionList);
        tx.removeAllViews();
        if (p.transactions() == null || p.transactions().isEmpty()) addText(tx, "No transactions yet.");
        else for (var x : p.transactions()) {
            addRow(tx, x.planName(), "৳" + String.format(java.util.Locale.US, "%.2f", x.amountMinor() / 100.0)
                            + " • " + x.status() + "\n" + safe(x.transactionId(), x.referenceCode()),
                    q -> Navigation.findNavController(v).navigate(R.id.action_profile_to_transactions));
        }
        ((TextView) v.findViewById(R.id.accountMeta)).setText("Account created: " + p.createdAt() + "\nStatus: " + p.status());
    }

    private int dp(int d) { return Math.round(d * getResources().getDisplayMetrics().density); }

    private void addRow(LinearLayout parent, String title, String sub, View.OnClickListener click) {
        if (parent.getChildCount() > 0) addDivider(parent);
        LinearLayout row = new LinearLayout(requireContext());
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        android.util.TypedValue tv = new android.util.TypedValue();
        requireContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setBackgroundResource(tv.resourceId);
        row.setOnClickListener(click);
        TextView t = new TextView(requireContext());
        t.setText(title);
        t.setTextSize(15);
        t.setTypeface(null, Typeface.BOLD);
        t.setTextColor(requireContext().getColor(R.color.text_primary));
        row.addView(t);
        TextView s = new TextView(requireContext());
        s.setText(sub);
        s.setTextSize(13);
        s.setLineSpacing(0, 1.2f);
        s.setTextColor(requireContext().getColor(R.color.text_secondary));
        row.addView(s);
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private void addBookmarkRow(LinearLayout parent, ProfileModels.BookmarkItem x, View.OnClickListener click) {
        if (parent.getChildCount() > 0) addDivider(parent);
        var ctx = requireContext();

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        android.util.TypedValue tv = new android.util.TypedValue();
        ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true);
        row.setBackgroundResource(tv.resourceId);
        row.setOnClickListener(click);

        // Top row: Title (left) + Source badge (right)
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(android.view.Gravity.TOP);

        String title = x.title() == null ? "" : x.title();
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1f);
        if (hasMath(title)) {
            SafeMathWebView mathView = new SafeMathWebView(ctx);
            mathView.setClickable(false);
            mathView.setFocusable(false);
            mathView.renderPreview(title,2);
            top.addView(mathView, titleLp);
        } else {
            TextView t = new TextView(ctx);
            t.setText(title);
            t.setTextSize(15);
            t.setTypeface(null, Typeface.BOLD);
            t.setTextColor(ctx.getColor(R.color.text_primary));
            t.setMaxLines(2);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            top.addView(t, titleLp);
        }

        // Source badge (e.g. "Dhaka Board 2017")
        String src = x.sourceLabel() == null ? "" : x.sourceLabel().trim();
        if (x.sourceYear() != null) {
            src = src.isEmpty() ? String.valueOf(x.sourceYear()) : src + " " + x.sourceYear();
        }
        if (!src.isEmpty()) {
            TextView badge = new TextView(new android.view.ContextThemeWrapper(ctx, R.style.Hsc_Tag_Primary), null, 0);
            badge.setText(src);
            LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(-2, -2);
            badgeLp.setMarginStart(dp(8));
            top.addView(badge, badgeLp);
        }

        row.addView(top, new LinearLayout.LayoutParams(-1, -2));

        // Subtitle: subject • chapter + personal note
        TextView s = new TextView(ctx);
        s.setText(x.subject() + " • " + x.chapter() + "\n" + (x.note() == null ? "No personal note" : x.note()));
        s.setTextSize(13);
        s.setLineSpacing(0, 1.2f);
        s.setTextColor(ctx.getColor(R.color.text_secondary));
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
        subLp.topMargin = dp(4);
        row.addView(s, subLp);

        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private boolean hasMath(String s) {
        return s != null && (s.contains("$") || s.contains("\\(") || s.contains("\\[") || s.contains("\\frac") || s.contains("\\sqrt"));
    }

    private void addText(LinearLayout l, String s) {
        TextView t = new TextView(requireContext());
        t.setText(s);
        t.setTextColor(requireContext().getColor(R.color.text_secondary));
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
        l.addView(t);
    }

    private void addDivider(LinearLayout l) {
        View d = new View(requireContext());
        d.setLayoutParams(new LinearLayout.LayoutParams(-1, 1));
        d.setBackgroundResource(R.color.divider);
        l.addView(d);
    }

    private String safe(String a, String b) { return a == null || a.isBlank() ? b : a; }

    private void passwordDialog() {
        LinearLayout l = new LinearLayout(requireContext());
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(24), dp(8), dp(24), 0);
        EditText cur = new EditText(requireContext());
        cur.setHint("Current password");
        cur.setInputType(0x81);
        EditText np = new EditText(requireContext());
        np.setHint("New password");
        np.setInputType(0x81);
        l.addView(cur);
        l.addView(np);
        new AlertDialog.Builder(requireContext()).setTitle("Change password").setView(l)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Update", (d, w) -> vm.password(new ProfileModels.PasswordChangeRequest(cur.getText().toString(), np.getText().toString())))
                .show();
    }

    private void pickImage() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, 900);
    }

    @Override public void onActivityResult(int r, int c, Intent data) {
        super.onActivityResult(r, c, data);
        if (r != 900 || c != Activity.RESULT_OK || data == null || data.getData() == null) return;
        try {
            Uri u = data.getData();
            String type = requireContext().getContentResolver().getType(u);
            if (type == null) type = "image/jpeg";
            InputStream in = requireContext().getContentResolver().openInputStream(u);
            byte[] bytes = read(in);
            RequestBody rb = RequestBody.create(bytes, MediaType.parse(type));
            vm.avatar(MultipartBody.Part.createFormData("file", "avatar", rb));
        } catch (Exception e) {
            error.setText("Could not read the selected image. Choose another image and try again.");
            ErrorDialog.show(this, "Could not read the selected image. Choose another image and try again.");
            error.setVisibility(View.VISIBLE);
        }
    }

    private byte[] read(InputStream in) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        in.close();
        return o.toByteArray();
    }
}
