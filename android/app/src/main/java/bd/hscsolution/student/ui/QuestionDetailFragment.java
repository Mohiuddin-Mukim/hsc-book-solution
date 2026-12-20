package bd.hscsolution.student.ui;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.annotation.*;
import androidx.fragment.app.Fragment;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import bd.hscsolution.student.HscApplication;
import bd.hscsolution.student.R;
import bd.hscsolution.student.content.*;

/** Book-like reader: question card, then structured solution (final answer + numbered steps). */
public final class QuestionDetailFragment extends Fragment {
    private QuestionDetailViewModel vm;
    private String questionId;
    private String currentLang = "bn";
    private LinearLayout content;
    private ScrollView scroll;
    private MaterialButton bookmark;
    private TextView error;
    private long detailOpenedAtMs;

    public QuestionDetailFragment(){ super(R.layout.fragment_question_detail); }

    @Override public void onViewCreated(@NonNull View view,@Nullable Bundle state) {
        super.onViewCreated(view,state);
        questionId = getArguments().getString("questionId");
        detailOpenedAtMs = System.currentTimeMillis();
        currentLang = getArguments().getString("language","bn");
        content = view.findViewById(R.id.readerContent);
        scroll = view.findViewById(R.id.readerScroll);
        bookmark = view.findViewById(R.id.bookmarkButton);
        error = view.findViewById(R.id.readerError);
        ProgressBar progress=view.findViewById(R.id.readerProgress);
        Button retry=view.findViewById(R.id.readerRetry);
        TextView title=view.findViewById(R.id.readerTitle);
        view.findViewById(R.id.readerBack).setOnClickListener(v -> Navigation.findNavController(v).popBackStack());

        MaterialButtonToggleGroup langToggle = view.findViewById(R.id.languageToggle);
        langToggle.check("en".equals(currentLang) ? R.id.langEn : R.id.langBn);
        langToggle.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            String next = checkedId == R.id.langEn ? "en" : "bn";
            if (next.equals(currentLang)) return;
            currentLang = next;
            vm.load(questionId, currentLang);
        });

        var c=((HscApplication)requireActivity().getApplication()).container();
        vm=new ViewModelProvider(this,new QuestionDetailViewModelFactory(c.contentRepository))
                .get(QuestionDetailViewModel.class);

        vm.actionError().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isBlank()) ErrorDialog.show(this, message);
        });

        vm.state().observe(getViewLifecycleOwner(), s -> {
            if (s instanceof QuestionDetailViewModel.Loading) {
                progress.setVisibility(View.VISIBLE); error.setVisibility(View.GONE);
            } else {
                progress.setVisibility(View.GONE);
            }
            if (s instanceof QuestionDetailViewModel.Error e) {
                error.setText(e.message()); error.setVisibility(View.VISIBLE);
                retry.setVisibility(View.VISIBLE);
                ErrorDialog.show(this, e.message(), () -> vm.load(questionId, currentLang));
            }
            if (s instanceof QuestionDetailViewModel.Success ok) {
                error.setVisibility(View.GONE); retry.setVisibility(View.GONE);
                title.setText(questionTitle(ok.detail()));
                render(ok.detail());
                bd.hscsolution.student.analytics.AnalyticsTracker.get(requireContext()).track(
                        "QUESTION_VIEW", java.util.Map.of("featureKey", "QUESTION_READER",
                                "screenName", "QUESTION_DETAIL", "questionId", questionId,
                                "chapterId", ok.detail().chapterId() == null ? "" : ok.detail().chapterId()));
                saveLastRead(ok.detail());
                boolean marked=ok.bookmark()!=null && ok.bookmark().bookmarked();
                bookmark.setText(marked ? R.string.bookmarked : R.string.bookmark);
                bookmark.setIconResource(marked ? R.drawable.ic_bookmark : R.drawable.ic_bookmark_border);
                bookmark.setOnClickListener(v -> {
                    if (marked) {
                        vm.toggleBookmark(questionId, true);
                        return;
                    }
                    EditText noteInput = new EditText(requireContext());
                    noteInput.setHint("Optional personal note");
                    noteInput.setMinLines(2);
                    noteInput.setMaxLines(4);
                    noteInput.setPadding(dp(14), dp(10), dp(14), dp(10));
                    new AlertDialog.Builder(requireContext())
                            .setTitle("Save bookmark")
                            .setMessage("Add a note for this question (optional).")
                            .setView(noteInput)
                            .setNegativeButton("Skip note", (dialog, which) -> vm.toggleBookmark(questionId, false, null))
                            .setPositiveButton("Save", (dialog, which) -> vm.toggleBookmark(questionId, false, noteInput.getText().toString()))
                            .show();
                });
                restorePosition();
            }
        });
        retry.setOnClickListener(v->vm.load(questionId,currentLang));
        vm.load(questionId,currentLang);
    }

    private String questionTitle(CatalogModels.QuestionDetail d) {
        return d.version()!=null ? ("Question • "+(d.version().marks()==null?"":d.version().marks()+" marks")) : "Question";
    }

    /** Feeds the Home "continue studying" card. */
    private void saveLastRead(CatalogModels.QuestionDetail d) {
        String type = d.questionType()==null ? "" : d.questionType();
        String ch = d.chapterCode()==null ? "" : d.chapterCode();
        String meta = (type + (type.isEmpty()||ch.isEmpty() ? "" : " • ") + ch).trim();
        requireContext().getSharedPreferences("reader",0).edit()
                .putString("last_q_id", questionId)
                .putString("last_q_lang", currentLang)
                .putString("last_q_title", questionTitle(d))
                .putString("last_q_meta", meta)
                .apply();
    }

    // ------------------------------------------------------------ rendering

    private void render(CatalogModels.QuestionDetail d) {
        content.removeAllViews();
        if (d.version()!=null) {
            // Preferred language না থাকলে notice (BN/EN toggle আগের মতোই কাজ করবে)
            String resolved = d.version().languageCode();
            if (resolved != null && !resolved.isBlank() && !resolved.equalsIgnoreCase(currentLang)) {
                LinearLayout warn = addCard(R.drawable.bg_note_card);
                String msg = "bn".equalsIgnoreCase(currentLang)
                        ? "এই প্রশ্নের বাংলা ভার্সন এখনও আপলোড করা হয়নি। ইংরেজি ভার্সন দেখানো হচ্ছে।"
                        : "This language version is not uploaded yet. Showing the available version (" + resolved + ").";
                addBody(warn, msg);
            }

            addLabel(getString(R.string.reader_question), R.color.primary);
            LinearLayout q = addCard(R.drawable.bg_reader_card);
            addBody(q, d.version().stem());
            addMedia(q, d.version().media());
            if (d.version().options()!=null && !d.version().options().isEmpty()) addMcq(q, d.version().options());
            if (d.version().explanations()!=null && !d.version().explanations().isEmpty()) {
                addLabel(getString(R.string.reader_explanation), R.color.accent);
                LinearLayout ex = addCard(R.drawable.bg_note_card);
                d.version().explanations().forEach(e->addBody(ex, e.explanation()));
            }
        }
        addLabel(getString(R.string.reader_solution), R.color.secondary);
        if (d.solution()!=null && d.solution().version()!=null) {
            var sv = d.solution().version();
            if (sv.languageCode() != null && d.version() != null
                    && !sv.languageCode().equalsIgnoreCase(d.version().languageCode())) {
                LinearLayout languageNotice = addCard(R.drawable.bg_note_card);
                String languageName = "bn".equalsIgnoreCase(sv.languageCode()) ? "বাংলা" : "English";
                addBody(languageNotice, "এই প্রশ্নের সমাধান " + languageName
                        + " ভাষায় পাওয়া যাচ্ছে। তাই প্রকাশিত সমাধানটি দেখানো হচ্ছে।");
            }
            if (sv.summary()!=null && !sv.summary().isBlank()) {
                LinearLayout sum = addCard(R.drawable.bg_reader_card);
                addBody(sum, sv.summary());
            }
            if (sv.finalAnswer()!=null && !sv.finalAnswer().isBlank()) {
                LinearLayout ans = addCard(R.drawable.bg_answer_card);
                TextView t = eyebrow(getString(R.string.reader_final_answer), R.color.on_primary_container);
                ans.addView(t);
                addBody(ans, sv.finalAnswer());
            }
            if (sv.steps()!=null && !sv.steps().isEmpty()) {
                LinearLayout steps = addCard(R.drawable.bg_reader_card);
                for (CatalogModels.SolutionStep step : sv.steps()) addStep(steps, step);
            }
        } else {
            LinearLayout none = addCard(R.drawable.bg_note_card);
            addBody(none, getString(R.string.reader_no_solution));
        }
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private void addLabel(String text, int colorRes) {
        TextView t = eyebrow(text, colorRes);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(content.getChildCount()==0 ? 0 : 24); lp.bottomMargin = dp(8);
        content.addView(t, lp);
    }

    private TextView eyebrow(String text, int colorRes) {
        TextView t = new TextView(requireContext());
        t.setText(text);
        t.setTextSize(11);
        t.setLetterSpacing(0.08f);
        t.setTypeface(null, Typeface.BOLD);
        t.setAllCaps(true);
        t.setTextColor(requireContext().getColor(colorRes));
        t.setPadding(dp(2), 0, 0, dp(6));
        return t;
    }

    private LinearLayout addCard(int bg) {
        LinearLayout card = new LinearLayout(requireContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(bg);
        card.setPadding(dp(20), dp(18), dp(20), dp(18));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(12);
        content.addView(card, lp);
        return card;
    }

    private void addBody(ViewGroup target, String text) {
        if (text == null || text.isBlank()) return;
        if (ReaderHtml.containsMath(text)) {
            SafeMathWebView w=new SafeMathWebView(requireContext());
            w.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(60)));
            w.render(text); target.addView(w);
        } else {
            TextView t=new TextView(requireContext()); t.setText(text); t.setTextSize(17);
            t.setTextColor(requireContext().getColor(R.color.text_primary));
            t.setLineSpacing(0,1.4f); t.setPadding(0,dp(2),0,dp(6));
            t.setTextIsSelectable(true);
            target.addView(t);
        }
    }

    private void addStep(ViewGroup target, CatalogModels.SolutionStep step) {
        LinearLayout head = new LinearLayout(requireContext());
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(0, dp(10), 0, dp(6));

        TextView badge = new TextView(requireContext());
        badge.setText(String.valueOf(step.stepNo()));
        badge.setGravity(Gravity.CENTER);
        badge.setTextSize(13);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setTextColor(requireContext().getColor(R.color.on_primary));
        badge.setBackgroundResource(R.drawable.bg_step_badge);
        head.addView(badge, new LinearLayout.LayoutParams(dp(28), dp(28)));

        TextView title = new TextView(requireContext());
        title.setText(step.title()==null?"":step.title());
        title.setTextSize(17);
        title.setTypeface(null, Typeface.BOLD);
        title.setTextColor(requireContext().getColor(R.color.text_primary));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(12));
        head.addView(title, tl);
        target.addView(head);

        LinearLayout body = new LinearLayout(requireContext());
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(40), 0, 0, dp(8));
        target.addView(body, new LinearLayout.LayoutParams(-1, -2));
        addBody(body, step.body());
        addMedia(body, step.media());
    }

    private void addMcq(ViewGroup target, java.util.List<CatalogModels.McqOption> options) {
        for (CatalogModels.McqOption o:options) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(o.correct() ? R.drawable.bg_option_correct : R.drawable.bg_reader_option);
            row.setPadding(dp(12), dp(10), dp(14), dp(10));

            TextView key = new TextView(requireContext());
            key.setText(o.optionKey()==null?"":o.optionKey());
            key.setGravity(Gravity.CENTER);
            key.setTextSize(13);
            key.setTypeface(null, Typeface.BOLD);
            key.setTextColor(requireContext().getColor(o.correct() ? R.color.surface : R.color.text_secondary));
            key.setBackgroundResource(o.correct() ? R.drawable.bg_option_key_correct : R.drawable.bg_option_key);
            row.addView(key, new LinearLayout.LayoutParams(dp(28), dp(28)));

            String optionText = o.optionText()==null?"":o.optionText();
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
            tl.setMarginStart(dp(12));
            if (ReaderHtml.containsMath(optionText)) {
                SafeMathWebView math = new SafeMathWebView(requireContext());
                math.setLayoutParams(tl);
                math.render(optionText);
                row.addView(math);
            } else {
                TextView t=new TextView(requireContext());
                t.setText(optionText);
                t.setTextSize(16);
                t.setLineSpacing(0,1.3f);
                t.setTextColor(requireContext().getColor(R.color.text_primary));
                row.addView(t, tl);
            }

            if (o.correct()) {
                ImageView check = new ImageView(requireContext());
                check.setImageResource(R.drawable.ic_check);
                check.setColorFilter(requireContext().getColor(R.color.success));
                check.setContentDescription(getString(R.string.correct_answer));
                row.addView(check, new LinearLayout.LayoutParams(dp(22), dp(22)));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1,-2);
            lp.topMargin = dp(10);
            target.addView(row, lp);
        }
    }

    private void addMedia(ViewGroup target, java.util.List<CatalogModels.MediaAsset> media) {
        if (media==null || media.isEmpty()) return;
        for (CatalogModels.MediaAsset m:media) {
            ZoomImageView image=new ZoomImageView(requireContext());
            int width=getResources().getDisplayMetrics().widthPixels-dp(72);
            image.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(dp(180), Math.min(dp(420), width))));
            image.setContentDescription(m.altText()==null? getString(R.string.solution_figure):m.altText());
            image.setAdjustViewBounds(true);
            Glide.with(this).load(resolve(m.localPath()!=null && !m.localPath().isBlank() ? m.localPath() : m.deliveryPath()))
                    .override(1600,1600).fitCenter().placeholder(R.drawable.bg_media_placeholder)
                    .error(R.drawable.bg_media_error).into(image);
            target.addView(image);
            if (m.caption()!=null && !m.caption().isBlank()) {
                TextView cap=new TextView(requireContext()); cap.setText(m.caption()); cap.setTextSize(13);
                cap.setTextColor(requireContext().getColor(R.color.text_secondary)); cap.setPadding(0,dp(4),0,dp(10));
                target.addView(cap);
            }
        }
    }

    private String resolve(String path) {
        if (path == null || path.isBlank()) return "";
        // Offline manifests rewrite media delivery URLs to file:// URIs.
        // Never prepend the API host to a local URI or an existing absolute path.
        if (path.startsWith("file://") || path.startsWith("content://")) return path;
        if (path.startsWith("http://") || path.startsWith("https://")) return path;
        java.io.File local = new java.io.File(path);
        if (local.isAbsolute() && local.exists()) return path;
        return bd.hscsolution.student.BuildConfig.API_BASE_URL.replace("/api/v1/","") + path;
    }

    private void restorePosition() {
        String key="reader_scroll_"+questionId;
        int y=requireContext().getSharedPreferences("reader",0).getInt(key,0);
        scroll.postDelayed(() -> scroll.scrollTo(0,y),180);
    }

    @Override public void onPause() {
        super.onPause();
        if (scroll!=null && questionId!=null)
            requireContext().getSharedPreferences("reader",0).edit()
                    .putInt("reader_scroll_"+questionId,scroll.getScrollY()).apply();
    }
    @Override public void onStop() {
        if (detailOpenedAtMs > 0 && isAdded()) {
            long duration = Math.min(3_600_000L, Math.max(0L, System.currentTimeMillis() - detailOpenedAtMs));
            bd.hscsolution.student.analytics.AnalyticsTracker.get(requireContext()).track(
                    "STUDY_TIME", java.util.Map.of("featureKey", "QUESTION_READER",
                            "screenName", "QUESTION_DETAIL", "questionId", questionId == null ? "" : questionId,
                            "durationMs", duration));
            detailOpenedAtMs = System.currentTimeMillis();
        }
        super.onStop();
    }
}

