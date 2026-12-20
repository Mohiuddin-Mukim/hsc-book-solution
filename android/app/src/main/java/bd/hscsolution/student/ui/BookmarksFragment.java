package bd.hscsolution.student.ui;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import java.util.List;

import bd.hscsolution.student.HscApplication;
import bd.hscsolution.student.R;
import bd.hscsolution.student.content.BookmarkModels;
import bd.hscsolution.student.content.ContentRepository;

public final class BookmarksFragment extends Fragment {
    private final ExecutorServiceCompat ex = new ExecutorServiceCompat();
    private LinearLayoutManager lm;
    private SwipeRefreshLayout swipeRefresh;
    private RecyclerView list;
    private TextView error;
    private EditText search, tag;
    private Spinner type;
    private ContentRepository repo;
    private BookmarkAdapter adapter;

    public BookmarksFragment() {
        super(R.layout.fragment_bookmarks);
    }

    @Override
    public void onViewCreated(@NonNull View v, @Nullable Bundle b) {
        super.onViewCreated(v, b);

        var c = ((HscApplication) requireActivity().getApplication()).container();
        repo = c.contentRepository;

        swipeRefresh = v.findViewById(R.id.refresh);
        list = v.findViewById(R.id.list);
        error = v.findViewById(R.id.error);
        search = v.findViewById(R.id.search);
        tag = v.findViewById(R.id.tag);
        type = v.findViewById(R.id.type);

        lm = new LinearLayoutManager(requireContext());
        list.setLayoutManager(lm);

        type.setAdapter(new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"All", "MCQ", "CQ", "NUMERICAL", "SHORT"}
        ));

        swipeRefresh.setOnRefreshListener(this::load);

        search.setOnEditorActionListener((a, action, e) -> {
            load();
            return false;
        });

        load();
    }

    private void load() {
        if (!isAdded()) return;

        error.setVisibility(View.GONE);
        if (swipeRefresh != null) {
            swipeRefresh.setRefreshing(true);
        }

        final String query = search.getText().toString();
        final String selectedType = type.getSelectedItem() != null ? type.getSelectedItem().toString() : "All";
        final String queryTag = tag.getText().toString();

        ex.run(() -> {
            try {
                var rows = repo.bookmarksDetailed(query, selectedType, queryTag);
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> render(rows));
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    String message = bd.hscsolution.student.network.UserFacingError.message(e);
                    error.setText(message);
                    error.setVisibility(View.VISIBLE);
                    ErrorDialog.show(this, message, this::load);
                    if (swipeRefresh != null) {
                        swipeRefresh.setRefreshing(false);
                    }
                });
            }
        });
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void render(List<BookmarkModels.BookmarkItem> rows) {
        if (!isAdded()) return;
        if (adapter != null) {
            list.setAdapter(null);
            adapter.dispose();
        }
        adapter = new BookmarkAdapter(rows);
        list.setAdapter(adapter);
        View empty = getView() == null ? null : getView().findViewById(R.id.bookmarksEmpty);
        if (empty != null) empty.setVisibility(rows == null || rows.isEmpty() ? View.VISIBLE : View.GONE);
        if (swipeRefresh != null) {
            swipeRefresh.setRefreshing(false);
        }
    }

    @Override
    public void onDestroyView() {
        if (adapter != null) {
            adapter.dispose();
            adapter = null;
        }
        if (list != null) list.setAdapter(null);
        super.onDestroyView();
    }

    private final class BookmarkAdapter extends RecyclerView.Adapter<BookmarkAdapter.H> {
        final List<BookmarkModels.BookmarkItem> rows;
        final Set<SafeMathWebView> mathViews = Collections.newSetFromMap(new IdentityHashMap<>());

        BookmarkAdapter(List<BookmarkModels.BookmarkItem> r) {
            rows = r;
        }

        class H extends RecyclerView.ViewHolder {
            final FrameLayout titlePreview;
            SafeMathWebView mathPreview;
            final TextView subject, typeTag, diffTag, note, sourceBadge;
            final View editNote;

            H(View v) {
                super(v);
                titlePreview = v.findViewById(R.id.bookmarkTitle);
                subject = v.findViewById(R.id.bookmarkSubject);
                typeTag = v.findViewById(R.id.bookmarkTypeTag);
                diffTag = v.findViewById(R.id.bookmarkDifficultyTag);
                note = v.findViewById(R.id.bookmarkNote);
                sourceBadge = v.findViewById(R.id.bookmarkSourceBadge);
                editNote = v.findViewById(R.id.bookmarkEditNote);
            }
        }

        @NonNull
        @Override
        public H onCreateViewHolder(@NonNull ViewGroup p, int viewType) {
            return new H(android.view.LayoutInflater.from(p.getContext()).inflate(R.layout.item_bookmark, p, false));
        }

        @Override
        public void onBindViewHolder(@NonNull H h, int i) {
            var x = rows.get(i);
            boolean hasNote = x.note() != null && !x.note().isBlank();
            h.titlePreview.removeAllViews();
            h.titlePreview.setContentDescription(x.title());
            if (ReaderHtml.containsMath(x.title())) {
                if (h.mathPreview == null) {
                    h.mathPreview = new SafeMathWebView(requireContext());
                    h.mathPreview.setLayoutParams(new FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(76)));
                    mathViews.add(h.mathPreview);
                }
                h.mathPreview.setContentDescription(x.title());
                h.mathPreview.renderPreview(x.title(), 4);
                h.titlePreview.addView(h.mathPreview);
            } else {
                TextView plain = new TextView(requireContext());
                plain.setText(x.title());
                plain.setTextSize(15);
                plain.setTextColor(requireContext().getColor(R.color.text_primary));
                plain.setLineSpacing(0, 1.45f);
                plain.setMaxLines(4);
                plain.setEllipsize(android.text.TextUtils.TruncateAt.END);
                plain.setTextIsSelectable(false);
                h.titlePreview.addView(plain, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            h.subject.setText(x.subject() + " • " + x.chapter());
            h.typeTag.setVisibility(x.questionType() == null ? View.GONE : View.VISIBLE);
            if (x.questionType() != null) h.typeTag.setText(x.questionType());
            h.diffTag.setVisibility(x.difficulty() == null ? View.GONE : View.VISIBLE);
            if (x.difficulty() != null) h.diffTag.setText(x.difficulty());
            String source = x.sourceLabel() == null ? "" : x.sourceLabel().trim();
            String badge = source.isEmpty() ? "" : source;
            if (x.sourceYear() != null) badge = badge.isEmpty() ? String.valueOf(x.sourceYear()) : badge + " " + x.sourceYear();
            h.sourceBadge.setText(badge);
            h.sourceBadge.setVisibility(badge.isBlank() ? View.GONE : View.VISIBLE);
            h.note.setText(hasNote ? x.note() : getString(R.string.add_personal_note));
            h.note.setAlpha(hasNote ? 1f : 0.7f);

            h.itemView.setOnClickListener(v -> {
                Bundle b = new Bundle();
                b.putString("questionId", x.questionId());
                b.putString("language", "bn");
                Navigation.findNavController(v).navigate(R.id.action_bookmarks_to_question, b);
            });

            View.OnClickListener edit = v -> {
                final EditText n = new EditText(requireContext());
                n.setText(x.note() == null ? "" : x.note());
                new AlertDialog.Builder(requireContext())
                        .setTitle("Personal note")
                        .setView(n)
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Save", (d, w) -> ex.run(() -> {
                            try {
                                repo.updateBookmarkNote(x.bookmarkId(), n.getText().toString());
                                if (!isAdded()) return;
                                requireActivity().runOnUiThread(BookmarksFragment.this::load);
                            } catch (Exception failure) {
                                if (!isAdded()) return;
                                String message = bd.hscsolution.student.network.UserFacingError.message(failure);
                                requireActivity().runOnUiThread(() -> ErrorDialog.show(BookmarksFragment.this, message));
                            }
                        }))
                        .show();
            };
            h.editNote.setOnClickListener(edit);
            h.itemView.setOnLongClickListener(v -> { edit.onClick(v); return true; });
        }

        void dispose() {
            for (SafeMathWebView view : mathViews) view.dispose();
            mathViews.clear();
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }
    }
}
