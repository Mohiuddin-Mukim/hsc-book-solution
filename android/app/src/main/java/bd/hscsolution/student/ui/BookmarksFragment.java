package bd.hscsolution.student.ui;

import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;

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
                    error.setText(e.getMessage() != null ? e.getMessage() : "Failed to load bookmarks");
                    error.setVisibility(View.VISIBLE);
                    if (swipeRefresh != null) {
                        swipeRefresh.setRefreshing(false);
                    }
                });
            }
        });
    }

    private void render(List<BookmarkModels.BookmarkItem> rows) {
        if (!isAdded()) return;
        list.setAdapter(new BookmarkAdapter(rows));
        if (swipeRefresh != null) {
            swipeRefresh.setRefreshing(false);
        }
    }

    private final class BookmarkAdapter extends RecyclerView.Adapter<BookmarkAdapter.H> {
        final List<BookmarkModels.BookmarkItem> rows;

        BookmarkAdapter(List<BookmarkModels.BookmarkItem> r) {
            rows = r;
        }

        class H extends RecyclerView.ViewHolder {
            TextView t;

            H(View v) {
                super(v);
                t = (TextView) v;
            }
        }

        @NonNull
        @Override
        public H onCreateViewHolder(@NonNull ViewGroup p, int viewType) {
            TextView t = new TextView(requireContext());
            t.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            ));
            t.setPadding(18, 16, 18, 16);
            t.setTextSize(15);
            t.setTextColor(requireContext().getColor(R.color.text_primary));
            return new H(t);
        }

        @Override
        public void onBindViewHolder(@NonNull H h, int i) {
            var x = rows.get(i);
            String noteText = (x.note() == null || x.note().isBlank()) ? "Add a personal note" : x.note();
            h.t.setText(
                    x.title() + "\n"
                            + x.subject() + " • " + x.chapter() + " • " + x.questionType() + "\n"
                            + noteText
            );

            h.t.setOnClickListener(v -> {
                Bundle b = new Bundle();
                b.putString("questionId", x.questionId());
                b.putString("language", "bn");
                Navigation.findNavController(v).navigate(R.id.action_bookmarks_to_question, b);
            });

            h.t.setOnLongClickListener(v -> {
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
                            } catch (Exception ignored) {
                            }
                        }))
                        .show();
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }
    }
}