package bd.hscsolution.student.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import androidx.annotation.*;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.activity.OnBackPressedCallback;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import bd.hscsolution.student.HscApplication;
import bd.hscsolution.student.R;
import bd.hscsolution.student.content.*;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

public final class QuestionListFragment extends Fragment {
    private CatalogViewModel vm;
    private String chapterId, chapterName, offlineManifestId, offlineLanguage = "bn";
    private int page = 0;
    private JsonObject openedBlock;
    private String restoredBlockJson;
    private EditText searchInput;
    private View searchLayout;
    private ImageButton searchToggle;
    private String currentSearchQuery = "";
    private boolean serverSearchActive;
    private boolean suppressSearchWatcher;
    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;
    private final ExecutorService searchExecutor = Executors.newSingleThreadExecutor();
    private final AtomicInteger searchGeneration = new AtomicInteger();
    private OnBackPressedCallback blockBackCallback;
    private boolean practiceMode;
    private boolean legacyFallback;
    private Spinner typeSpinner, difficultySpinner;
    private EditText minMarks, maxMarks;
    private RecyclerView list;
    private ProgressBar progress;
    private TextView error, empty, pageLabel, pageTitle;
    private Button retry, prev, next, backToBlocks;
    private com.google.android.material.button.MaterialButton modeToggle, filterToggle;
    private ChapterBlockAdapter blockAdapter;
    private QuestionAdapter practiceAdapter;
    private final ExecutorService sequenceExecutor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private List<JsonObject> cachedBlocks = List.of();

    public QuestionListFragment() { super(R.layout.fragment_question_list); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        chapterId = getArguments().getString("chapterId");
        offlineManifestId = getArguments().getString("offlineManifestId");
        offlineLanguage = getArguments().getString("language", "bn");
        chapterName = getArguments().getString("chapterName");
        restoredBlockJson = state == null ? null : state.getString("openedBlockJson");
        currentSearchQuery = state == null ? "" : state.getString("searchQuery", "");
        serverSearchActive = false;
        pageTitle = view.findViewById(R.id.pageTitle);
        pageTitle.setText(chapterName == null ? "Chapter content" : chapterName);
        list = view.findViewById(R.id.questionList);
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        progress = view.findViewById(R.id.catalogProgress);
        error = view.findViewById(R.id.catalogError);
        empty = view.findViewById(R.id.emptyState);
        retry = view.findViewById(R.id.retryButton);
        pageLabel = view.findViewById(R.id.pageLabel);
        prev = view.findViewById(R.id.prevButton);
        next = view.findViewById(R.id.nextButton);
        backToBlocks = view.findViewById(R.id.backToBlocks);
        modeToggle = view.findViewById(R.id.modeToggle);
        filterToggle = view.findViewById(R.id.filterToggle);

        practiceAdapter = new QuestionAdapter(item -> openQuestion(view, item));
        blockAdapter = new ChapterBlockAdapter(this::openBlock);
        searchToggle = view.findViewById(R.id.contentSearchToggle);
        searchLayout = view.findViewById(R.id.contentSearchLayout);
        searchInput = view.findViewById(R.id.contentSearchInput);
        searchToggle.setOnClickListener(v -> toggleSearch());
        searchInput.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (suppressSearchWatcher) return;
                currentSearchQuery = s == null ? "" : s.toString().trim();
                page = 0;
                if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
                pendingSearch = () -> applyContentSearch(currentSearchQuery);
                searchHandler.postDelayed(pendingSearch, 280);
            }
            @Override public void afterTextChanged(android.text.Editable e) {}
        });
        // Restored search text must not implicitly reopen the search panel.
        if (!currentSearchQuery.isBlank()) {
            suppressSearchWatcher = true;
            searchInput.setText(currentSearchQuery);
            searchInput.setSelection(searchInput.length());
            searchLayout.setVisibility(View.GONE);
            suppressSearchWatcher = false;
        }
        installContentToolbarActions();
        blockBackCallback = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() {
                if (openedBlock != null && offlineManifestId == null && !practiceMode) {
                    showBookSequence();
                    return;
                }
                setEnabled(false);
                requireActivity().getOnBackPressedDispatcher().onBackPressed();
            }
        };
        requireActivity().getOnBackPressedDispatcher().addCallback(getViewLifecycleOwner(), blockBackCallback);
        typeSpinner = view.findViewById(R.id.typeSpinner);
        difficultySpinner = view.findViewById(R.id.difficultySpinner);
        minMarks = view.findViewById(R.id.minMarksInput);
        maxMarks = view.findViewById(R.id.maxMarksInput);
        String[] types = {"All types", "MCQ", "CQ", "SHORT", "NUMERICAL"};
        String[] diffs = {"All difficulties", "EASY", "MEDIUM", "HARD"};
        typeSpinner.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, types));
        difficultySpinner.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, diffs));

        var container = ((HscApplication) requireActivity().getApplication()).container();
        vm = new ViewModelProvider(this, new CatalogViewModelFactory(container.contentRepository)).get(CatalogViewModel.class);
        vm.state().observe(getViewLifecycleOwner(), this::onPracticeState);

        View filterCard = view.findViewById(R.id.filterCard);
        View filterBody = view.findViewById(R.id.filterBody);
        if (offlineManifestId != null) {
            // Offline package question listing remains unchanged.
            practiceMode = true;
            modeToggle.setVisibility(View.GONE);
            filterToggle.setVisibility(View.GONE);
            filterCard.setVisibility(View.GONE);
            backToBlocks.setVisibility(View.GONE);
            view.findViewById(R.id.questionPager).setVisibility(View.VISIBLE);
            practiceAdapter.setOffline(true);
            list.setAdapter(practiceAdapter);
            retry.setOnClickListener(v -> { page = 0; load(); });
            prev.setOnClickListener(v -> { if (page > 0) { page--; load(); } });
            next.setOnClickListener(v -> { page++; load(); });
            view.findViewById(R.id.applyFilterButton).setOnClickListener(v -> { page = 0; load(); });
            load();
            return;
        }

        // Default student chapter view is the original textbook block sequence.
        practiceMode = false;
        list.setAdapter(blockAdapter);
        view.findViewById(R.id.questionPager).setVisibility(View.GONE);
        filterToggle.setVisibility(View.GONE);
        filterCard.setVisibility(View.GONE);
        modeToggle.setText("Practice mode");
        modeToggle.setOnClickListener(v -> togglePracticeMode());
        filterToggle.setOnClickListener(v ->
                filterBody.setVisibility(filterBody.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        view.findViewById(R.id.applyFilterButton).setOnClickListener(v -> { page = 0; load(); });
        backToBlocks.setOnClickListener(v -> showBookSequence());
        retry.setOnClickListener(v -> {
            if (serverSearchActive && !currentSearchQuery.isBlank()) applyContentSearch(currentSearchQuery);
            else if (practiceMode) { page = 0; load(); }
            else loadChapterBlocks();
        });
        prev.setOnClickListener(v -> { if (page > 0) { page--; if (serverSearchActive) applyContentSearch(currentSearchQuery); else load(); } });
        next.setOnClickListener(v -> { page++; if (serverSearchActive) applyContentSearch(currentSearchQuery); else load(); });
        loadChapterBlocks();
    }

    private void openQuestion(View view, CatalogModels.PublishedQuestionItem item) {
        bd.hscsolution.student.analytics.AnalyticsTracker.get(requireContext()).track(
                "QUESTION_DETAIL_VIEW", java.util.Map.of("featureKey", "QUESTION_READER",
                        "screenName", "QUESTION_DETAIL", "chapterId", chapterId == null ? "" : chapterId,
                        "questionId", item.id()));
        // The list-level callback is only for navigating from an opened block to
        // the chapter's block sequence. It must never intercept Detail's Back.
        if (blockBackCallback != null) blockBackCallback.setEnabled(false);
        Bundle b = new Bundle();
        b.putString("questionId", item.id());
        b.putString("language", offlineLanguage);
        Navigation.findNavController(view).navigate(R.id.action_question_list_to_detail, b);
    }

    private void loadChapterBlocks() {
        if (offlineManifestId != null || practiceMode || !isAdded()) return;
        progress.setVisibility(View.VISIBLE);
        error.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);
        var container = ((HscApplication) requireActivity().getApplication()).container();
        String selectedChapter = chapterId;
        sequenceExecutor.execute(() -> {
            try {
                JsonObject response = container.contentRepository.chapterContent(selectedChapter, offlineLanguage);
                JsonArray values = response.has("blocks") && response.get("blocks").isJsonArray()
                        ? response.getAsJsonArray("blocks") : new JsonArray();
                List<JsonObject> result = new ArrayList<>();
                for (JsonElement value : values) if (value.isJsonObject()) result.add(value.getAsJsonObject());
                mainHandler.post(() -> {
                    if (!isAdded() || practiceMode) return;
                    cachedBlocks = result;
                    blockAdapter.submit(result);
                    progress.setVisibility(View.GONE);
                    error.setVisibility(View.GONE);
                    retry.setVisibility(View.GONE);
                    pageTitle.setText(chapterName == null ? "Chapter content" : chapterName);
                    if (result.isEmpty()) {
                        // Backward compatibility: older chapters may have published questions but no blocks yet.
                        legacyFallback = true;
                        practiceMode = true;
                        modeToggle.setVisibility(View.GONE);
                        filterToggle.setVisibility(View.VISIBLE);
                        requireView().findViewById(R.id.filterCard).setVisibility(View.VISIBLE);
                        requireView().findViewById(R.id.questionPager).setVisibility(View.VISIBLE);
                        list.setAdapter(practiceAdapter);
                        page = 0;
                        load();
                    } else {
                        legacyFallback = false;
                        list.setAdapter(blockAdapter);
                        empty.setVisibility(blockAdapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
                        if (restoredBlockJson != null) {
                            try {
                                JsonObject savedBlock = com.google.gson.JsonParser.parseString(restoredBlockJson).getAsJsonObject();
                                String savedId = text(savedBlock, "id");
                                JsonObject currentBlock = null;
                                for (JsonObject candidate : result) {
                                    if (savedId.equals(text(candidate, "id"))) { currentBlock = candidate; break; }
                                }
                                if (currentBlock != null) openBlock(currentBlock);
                            } catch (Exception ignored) { }
                            restoredBlockJson = null;
                        }
                    }
                });
            } catch (Exception ex) {
                mainHandler.post(() -> {
                    if (!isAdded() || practiceMode) return;
                    progress.setVisibility(View.GONE);
                    String message = bd.hscsolution.student.network.UserFacingError.message(ex);
                    error.setText(message);
                    error.setVisibility(View.VISIBLE);
                    retry.setVisibility(View.VISIBLE);
                    if (ex instanceof bd.hscsolution.student.network.ApiException api
                            && api.error() != null && api.error().httpCode() == 403) {
                        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                                .setTitle("Premium access required")
                                .setMessage("This chapter is included with premium access and is not available to the current account.\n\nThis app is a reading-only companion; purchases are not offered inside the app. If you have already purchased access, sign in with the same account and try again. Information about purchasing access is provided outside the app.")
                                .setPositiveButton("Got it", null)
                                .show();
                    } else {
                        ErrorDialog.show(this, message, this::loadChapterBlocks);
                    }
                });
            }
        });
    }

    private void openBlock(JsonObject block) {
        openedBlock = block.deepCopy();
        bd.hscsolution.student.analytics.AnalyticsTracker.get(requireContext()).track(
                "BLOCK_VIEW", java.util.Map.of("featureKey", "CHAPTER_CONTENT",
                        "screenName", "BLOCK_LIST", "chapterId", chapterId == null ? "" : chapterId,
                        "blockId", text(block, "id")));
        if (blockBackCallback != null) blockBackCallback.setEnabled(true);
        List<CatalogModels.PublishedQuestionItem> questions = new ArrayList<>();
        Map<String,String> labels = new HashMap<>();
        JsonArray items = block.has("items") && block.get("items").isJsonArray()
                ? block.getAsJsonArray("items") : new JsonArray();
        collectBlockQuestions(items, questions, labels);
        practiceAdapter.setOffline(false);
        practiceAdapter.setPageOffset(0);
        practiceAdapter.setNumberLabels(labels);
        practiceAdapter.setSearchQuery(currentSearchQuery);
        practiceAdapter.submit(questions);
        if (!currentSearchQuery.isBlank() && practiceAdapter.getItemCount() == 0) {
            // The query may have matched only the block title. Show the block's questions in that case.
            currentSearchQuery = "";
            searchInput.setText("");
            practiceAdapter.setSearchQuery("");
        }
        list.setAdapter(practiceAdapter);
        backToBlocks.setVisibility(View.VISIBLE);
        empty.setVisibility(questions.isEmpty() ? View.VISIBLE : View.GONE);
        String number = text(block, "numberLabel");
        String title = text(block, "title");
        if (!number.isBlank() && title.regionMatches(true, 0, number, 0, number.length())) {
            title = title.substring(number.length()).replaceFirst("^[\\s:–—.\\-]+", "").trim();
        }
        pageTitle.setText((number.isBlank() ? "" : number + "  ") + (title.isBlank() ? text(block, "blockType") : title));
        progress.setVisibility(View.GONE);
        error.setVisibility(View.GONE);
        viewPracticeControlsForBlock();
    }

    private void collectBlockQuestions(JsonArray items, List<CatalogModels.PublishedQuestionItem> out,
                                       Map<String,String> labels) {
        for (JsonElement element : items) {
            if (!element.isJsonObject()) continue;
            JsonObject item = element.getAsJsonObject();
            if ("QUESTION".equals(text(item, "nodeType")) && item.has("question") && item.get("question").isJsonObject()) {
                JsonObject q = item.getAsJsonObject("question");
                String id = text(q, "id");
                if (!id.isBlank()) {
                    BigDecimal marks = q.has("marks") && !q.get("marks").isJsonNull() ? q.get("marks").getAsBigDecimal() : null;
                    String sourceLabel = text(q, "sourceLabel");
                    Short sourceYear = q.has("sourceYear") && !q.get("sourceYear").isJsonNull()
                            ? q.get("sourceYear").getAsShort() : null;
                    String stem = text(q, "stem");
                    String label = text(item, "numberLabel");
                    out.add(new CatalogModels.PublishedQuestionItem(id, text(q, "chapterId"),
                            text(q, "chapterCode"), text(q, "questionType"), text(q, "difficulty"),
                            marks, text(q, "publishedVersionId"),
                            sourceLabel.isBlank() ? null : sourceLabel, sourceYear,
                            stem.isBlank() ? null : stem,
                            label.isBlank() ? null : label));
                    if (!label.isBlank()) labels.put(id, label);
                }
            }
            if (item.has("children") && item.get("children").isJsonArray())
                collectBlockQuestions(item.getAsJsonArray("children"), out, labels);
        }
    }

    private void viewPracticeControlsForBlock() {
        filterToggle.setVisibility(View.GONE);
        requireView().findViewById(R.id.filterCard).setVisibility(View.GONE);
        requireView().findViewById(R.id.questionPager).setVisibility(View.GONE);
    }

    private void showBookSequence() {
        if (legacyFallback) return;
        openedBlock = null;
        serverSearchActive = false;
        searchGeneration.incrementAndGet();
        if (blockBackCallback != null) blockBackCallback.setEnabled(false);
        practiceMode = false;
        page = 0;
        list.setAdapter(blockAdapter);
        blockAdapter.setSearchQuery("");
        if (searchInput != null && searchInput.getText() != null && !searchInput.getText().toString().isBlank()) {
            searchInput.setText("");
        }
        currentSearchQuery = "";
        practiceAdapter.setNumberLabels(Collections.emptyMap());
        practiceAdapter.setSearchQuery("");
        backToBlocks.setVisibility(View.GONE);
        filterToggle.setVisibility(View.GONE);
        requireView().findViewById(R.id.filterCard).setVisibility(View.GONE);
        requireView().findViewById(R.id.questionPager).setVisibility(View.GONE);
        modeToggle.setText("Practice mode");
        updateToolbarPracticeLabel();
        pageTitle.setText(chapterName == null ? "Chapter content" : chapterName);
        empty.setVisibility(blockAdapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
        error.setVisibility(View.GONE);
        progress.setVisibility(View.GONE);
    }

    private void onPracticeState(CatalogState state) {
        if (serverSearchActive) return;
        if (state instanceof CatalogState.Loading) {
            progress.setVisibility(View.VISIBLE);
            error.setVisibility(View.GONE);
            retry.setVisibility(View.GONE);
            empty.setVisibility(View.GONE);
        } else progress.setVisibility(View.GONE);
        if (state instanceof CatalogState.Error e) {
            String message = e.message() == null || e.message().isBlank()
                    ? getString(R.string.catalog_load_error) : e.message();
            error.setText(message);
            error.setVisibility(View.VISIBLE);
            retry.setVisibility(View.VISIBLE);
            empty.setVisibility(View.GONE);
            ErrorDialog.show(this, message, () -> { page = 0; load(); });
        }
        if (state instanceof CatalogState.Success ok) {
            @SuppressWarnings("unchecked")
            var d = (CatalogModels.PageResponse<CatalogModels.PublishedQuestionItem>) ok.data();
            practiceAdapter.setPageOffset(d.page() * Math.max(1, d.size()));
            practiceAdapter.setNumberLabels(Collections.emptyMap());
            practiceAdapter.submit(d.items());
            if (practiceMode || offlineManifestId != null) list.setAdapter(practiceAdapter);
            empty.setVisibility(d.items().isEmpty() ? View.VISIBLE : View.GONE);
            error.setVisibility(View.GONE);
            retry.setVisibility(View.GONE);
            pageLabel.setText(getString(R.string.page_x_of_y, d.page() + 1, Math.max(1, d.totalPages())));
            prev.setEnabled(d.page() > 0);
            next.setEnabled(d.page() + 1 < d.totalPages());
        }
    }

    private void installContentToolbarActions() {
        if (!(requireActivity() instanceof bd.hscsolution.student.MainActivity)) return;
        com.google.android.material.appbar.MaterialToolbar toolbar =
                requireActivity().findViewById(R.id.topAppBar);
        if (toolbar == null) return;
        toolbar.getMenu().clear();
        android.view.MenuItem practice = toolbar.getMenu().add(0, 9101, 0, "Practice");
        practice.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
        android.view.MenuItem search = toolbar.getMenu().add(0, 9102, 1, getString(R.string.search));
        search.setIcon(R.drawable.ic_search);
        search.setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
        toolbar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == 9101) {
                togglePracticeMode();
                return true;
            }
            if (item.getItemId() == 9102) {
                toggleSearch();
                return true;
            }
            return false;
        });
    }

    private void updateToolbarPracticeLabel() {
        if (!isAdded()) return;
        com.google.android.material.appbar.MaterialToolbar toolbar =
                requireActivity().findViewById(R.id.topAppBar);
        if (toolbar == null) return;
        android.view.MenuItem item = toolbar.getMenu().findItem(9101);
        if (item != null) item.setTitle(practiceMode ? "Book sequence" : "Practice");
    }

    private void togglePracticeMode() {
        bd.hscsolution.student.analytics.AnalyticsTracker.get(requireContext()).track(
                "PRACTICE_ACTIVITY", java.util.Map.of("featureKey", "PRACTICE",
                        "screenName", "QUESTION_LIST", "chapterId", chapterId == null ? "" : chapterId,
                        "action", practiceMode ? "EXIT_PRACTICE" : "ENTER_PRACTICE"));
        if (practiceMode) {
            showBookSequence();
            return;
        }
        practiceMode = true;
        page = 0;
        list.setAdapter(practiceAdapter);
        backToBlocks.setVisibility(View.GONE);
        filterToggle.setVisibility(View.VISIBLE);
        requireView().findViewById(R.id.filterCard).setVisibility(View.VISIBLE);
        requireView().findViewById(R.id.questionPager).setVisibility(View.VISIBLE);
        modeToggle.setText("Book sequence");
        updateToolbarPracticeLabel();
        load();
    }

    private void toggleSearch() {
        boolean show = searchLayout.getVisibility() != View.VISIBLE;
        searchLayout.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) {
            searchInput.requestFocus();
            searchInput.postDelayed(() -> {
                if (!isAdded()) return;
                android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                        requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(searchInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }, 120);
        } else {
            searchInput.setText("");
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                    requireContext().getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
            searchInput.clearFocus();
        }
    }

    private void applyContentSearch(String query) {
        if (!isAdded()) return;
        String q = query == null ? "" : query.trim();
        if (openedBlock != null) {
            practiceAdapter.setSearchQuery(q);
            empty.setVisibility(practiceAdapter.getItemCount() == 0 ? View.VISIBLE : View.GONE);
            empty.setText("No questions match your search.");
            return;
        }
        if (!practiceMode || offlineManifestId != null) {
            if (offlineManifestId != null) practiceAdapter.setSearchQuery(q);
            else blockAdapter.setSearchQuery(q);
            int count = offlineManifestId != null ? practiceAdapter.getItemCount() : blockAdapter.getItemCount();
            empty.setText(offlineManifestId != null ? "No questions match your search." : "No blocks or questions match your search.");
            empty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
            return;
        }
        int token = searchGeneration.incrementAndGet();
        if (q.isBlank()) {
            serverSearchActive = false;
            practiceAdapter.setSearchQuery("");
            load();
            return;
        }
        serverSearchActive = true;
        progress.setVisibility(View.VISIBLE);
        error.setVisibility(View.GONE);
        retry.setVisibility(View.GONE);
        empty.setVisibility(View.GONE);
        var repository = ((HscApplication) requireActivity().getApplication()).container().contentRepository;
        String type = typeSpinner.getSelectedItemPosition() == 0 ? null : typeSpinner.getSelectedItem().toString();
        String diff = difficultySpinner.getSelectedItemPosition() == 0 ? null : difficultySpinner.getSelectedItem().toString();
        int requestedPage = page;
        searchExecutor.execute(() -> {
            try {
                CatalogModels.SearchPageResponse response = repository.search(q, null, null, chapterId,
                        offlineLanguage, type, diff, requestedPage, 50);
                List<CatalogModels.PublishedQuestionItem> found = new ArrayList<>();
                if (response.content() != null) for (CatalogModels.SearchResult row : response.content()) {
                    found.add(new CatalogModels.PublishedQuestionItem(row.id(), row.chapterId(), row.chapterCode(),
                            row.questionType(), row.difficulty(), row.marks(), row.versionId(), null, null,
                            row.stemPreview(), row.numberLabel()));
                }
                mainHandler.post(() -> {
                    if (!isAdded() || getView() == null || searchGeneration.get() != token) return;
                    progress.setVisibility(View.GONE);
                    practiceAdapter.setNumberLabels(Collections.emptyMap());
                    practiceAdapter.setSearchQuery("");
                    practiceAdapter.setPageOffset(response.page() * Math.max(1, response.size()));
                    practiceAdapter.submit(found);
                    list.setAdapter(practiceAdapter);
                    empty.setText("No questions match your search.");
                    empty.setVisibility(found.isEmpty() ? View.VISIBLE : View.GONE);
                    pageLabel.setText(getString(R.string.page_x_of_y, response.page() + 1, Math.max(1, response.totalPages())));
                    prev.setEnabled(response.page() > 0);
                    next.setEnabled(response.page() + 1 < response.totalPages());
                });
            } catch (Exception failure) {
                mainHandler.post(() -> {
                    if (!isAdded() || getView() == null || searchGeneration.get() != token) return;
                    progress.setVisibility(View.GONE);
                    String message = bd.hscsolution.student.network.UserFacingError.message(failure);
                    error.setText(message);
                    error.setVisibility(View.VISIBLE);
                    retry.setVisibility(View.VISIBLE);
                    ErrorDialog.show(this, message, () -> applyContentSearch(q));
                });
            }
        });
    }

    @Override public void onResume() {
        super.onResume();
        if (blockBackCallback != null) {
            blockBackCallback.setEnabled(openedBlock != null && offlineManifestId == null && !practiceMode);
        }
    }

    @Override public void onSaveInstanceState(@NonNull Bundle outState) {
        if (openedBlock != null) outState.putString("openedBlockJson", openedBlock.toString());
        outState.putString("searchQuery", currentSearchQuery);
        super.onSaveInstanceState(outState);
    }

    private String text(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() ? object.get(key).getAsString() : "";
    }

    private void load() {
        String type = typeSpinner.getSelectedItemPosition() == 0 ? null : typeSpinner.getSelectedItem().toString();
        String diff = difficultySpinner.getSelectedItemPosition() == 0 ? null : difficultySpinner.getSelectedItem().toString();
        String min = minMarks.getText() == null ? null : minMarks.getText().toString().trim();
        String max = maxMarks.getText() == null ? null : maxMarks.getText().toString().trim();
        if (min != null && min.isBlank()) min = null;
        if (max != null && max.isBlank()) max = null;
        if (offlineManifestId != null) vm.offlineQuestions(offlineManifestId, offlineLanguage, type, diff, min, max, page);
        else vm.questions(chapterId, type, diff, min, max, page);
    }

    @Override public void onDestroyView() {
        if (isAdded()) {
            com.google.android.material.appbar.MaterialToolbar toolbar =
                    requireActivity().findViewById(R.id.topAppBar);
            if (toolbar != null) {
                toolbar.getMenu().clear();
                toolbar.setOnMenuItemClickListener(null);
            }
        }
        if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
        searchGeneration.incrementAndGet();
        super.onDestroyView();
    }

    @Override public void onDestroy() {
        if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
        searchGeneration.incrementAndGet();
        sequenceExecutor.shutdownNow();
        searchExecutor.shutdownNow();
        super.onDestroy();
    }
}
