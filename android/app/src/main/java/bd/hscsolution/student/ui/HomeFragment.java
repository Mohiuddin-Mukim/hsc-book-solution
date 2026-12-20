package bd.hscsolution.student.ui;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import bd.hscsolution.student.HscApplication;
import bd.hscsolution.student.R;
import bd.hscsolution.student.commerce.CommerceViewModel;
import bd.hscsolution.student.commerce.CommerceViewModelFactory;
import bd.hscsolution.student.content.CatalogModels;
import bd.hscsolution.student.content.CatalogState;
import bd.hscsolution.student.content.CatalogViewModel;
import bd.hscsolution.student.content.CatalogViewModelFactory;
import bd.hscsolution.student.theme.ThemeManager;
import com.google.android.material.button.MaterialButton;
import java.util.Calendar;
import java.util.List;

/** Study dashboard. Logout moved to Profile; Search/Offline/Profile are bottom-nav tabs. */
public final class HomeFragment extends Fragment {
    public HomeFragment() { super(R.layout.fragment_home); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);

        bindHeader(view);

        view.findViewById(R.id.searchButton).setOnClickListener(v ->
                Navigation.findNavController(view).navigate(R.id.action_home_to_search));
        view.findViewById(R.id.bookmarksShortcut).setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_home_to_bookmarks));
        view.findViewById(R.id.themeQuickToggle).setOnClickListener(v ->
                ThemeManager.toggle(requireContext()));

        bindResume(view);

        TextView network = view.findViewById(R.id.networkState);
        ProgressBar progress = view.findViewById(R.id.catalogProgress);
        TextView error = view.findViewById(R.id.catalogError);
        TextView empty = view.findViewById(R.id.emptyState);
        MaterialButton retry = view.findViewById(R.id.retryButton);
        RecyclerView list = view.findViewById(R.id.subjectList);
        int span = Math.max(2, getResources().getConfiguration().screenWidthDp / 170);
        list.setLayoutManager(new GridLayoutManager(requireContext(), span));
        SubjectAdapter adapter = new SubjectAdapter(item -> {
            Bundle args = new Bundle();
            args.putString("subjectId", item.id());
            args.putString("subjectName", item.name());
            Navigation.findNavController(view).navigate(R.id.action_home_to_papers, args);
        });
        list.setAdapter(adapter);

        var container = ((HscApplication) requireActivity().getApplication()).container();

        CommerceViewModel commerceVm = new ViewModelProvider(this,
                new CommerceViewModelFactory(container.commerceRepository)).get(CommerceViewModel.class);
        commerceVm.error().observe(getViewLifecycleOwner(), message -> {
            if (message != null && !message.isBlank()) ErrorDialog.show(this, message, commerceVm::loadNotifications);
        });
        commerceVm.notifications().observe(getViewLifecycleOwner(), notes -> {
            if (notes == null || notes.isEmpty()) return;
            var n = notes.get(0);
            Toast.makeText(requireContext(), n.title() + ": " + n.message(), Toast.LENGTH_LONG).show();
            commerceVm.markNotificationRead(n.id());
        });
        commerceVm.loadNotifications();

        CatalogViewModel catalogVm = new ViewModelProvider(this,
                new CatalogViewModelFactory(container.contentRepository)).get(CatalogViewModel.class);
        catalogVm.state().observe(getViewLifecycleOwner(), catalogState -> {
            if (catalogState instanceof CatalogState.Loading) {
                progress.setVisibility(View.VISIBLE);
                error.setVisibility(View.GONE);
                retry.setVisibility(View.GONE);
                empty.setVisibility(View.GONE);
            } else {
                progress.setVisibility(View.GONE);
            }
            if (catalogState instanceof CatalogState.Error failure) {
                error.setText(failure.message());
                error.setVisibility(View.VISIBLE);
                retry.setVisibility(View.VISIBLE);
                empty.setVisibility(View.GONE);
                list.setVisibility(View.GONE);
                ErrorDialog.show(this, failure.message(), catalogVm::subjects);
            } else if (catalogState instanceof CatalogState.Success success) {
                @SuppressWarnings("unchecked")
                CatalogModels.PageResponse<CatalogModels.SubjectItem> page =
                        (CatalogModels.PageResponse<CatalogModels.SubjectItem>) success.data();
                List<CatalogModels.SubjectItem> subjects = page == null ? List.of() : page.items();
                adapter.submit(subjects);
                boolean none = subjects == null || subjects.isEmpty();
                error.setVisibility(View.GONE);
                retry.setVisibility(View.GONE);
                empty.setVisibility(none ? View.VISIBLE : View.GONE);
                list.setVisibility(none ? View.GONE : View.VISIBLE);
            }
        });
        retry.setOnClickListener(v -> catalogVm.subjects());
        catalogVm.subjects();

        ConnectivityMonitor monitor = new ConnectivityMonitor(requireContext());
        monitor.start();
        monitor.connected().observe(getViewLifecycleOwner(), ok -> {
            boolean on = Boolean.TRUE.equals(ok);
            network.setText(on ? R.string.online : R.string.offline);
            network.setBackgroundResource(on ? R.drawable.bg_tag_secondary : R.drawable.bg_tag_accent);
            network.setTextColor(requireContext().getColor(on ? R.color.on_secondary_container : R.color.on_accent_container));
        });
        getViewLifecycleOwner().getLifecycle().addObserver(new androidx.lifecycle.DefaultLifecycleObserver() {
            @Override public void onDestroy(@NonNull androidx.lifecycle.LifecycleOwner owner) { monitor.stop(); }
        });
    }

    private void bindHeader(View view) {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        int greeting = h < 5 ? R.string.greeting_night : h < 12 ? R.string.greeting_morning
                : h < 17 ? R.string.greeting_afternoon : h < 21 ? R.string.greeting_evening : R.string.greeting_night;
        ((TextView) view.findViewById(R.id.homeGreeting)).setText(greeting);
        String name = requireContext().getSharedPreferences("ui", 0).getString("display_name", null);
        if (name != null && !name.isBlank()) {
            String first = name.trim().split("\\s+")[0];
            ((TextView) view.findViewById(R.id.homeTitle)).setText(getString(R.string.greeting_name, first));
        }
    }

    /** Reader stores the last opened question in prefs "reader" (see QuestionDetailFragment). */
    private void bindResume(View view) {
        SharedPreferences p = requireContext().getSharedPreferences("reader", 0);
        String id = p.getString("last_q_id", null);
        View card = view.findViewById(R.id.resumeCard);
        if (id == null) { card.setVisibility(View.GONE); return; }
        String lang = p.getString("last_q_lang", "bn");
        ((TextView) view.findViewById(R.id.resumeTitle)).setText(p.getString("last_q_title", getString(R.string.resume_default_title)));
        ((TextView) view.findViewById(R.id.resumeMeta)).setText(p.getString("last_q_meta", ""));
        card.setVisibility(View.VISIBLE);
        View.OnClickListener go = v -> {
            Bundle b = new Bundle();
            b.putString("questionId", id);
            b.putString("language", lang);
            Navigation.findNavController(view).navigate(R.id.action_home_to_question, b);
        };
        card.setOnClickListener(go);
        view.findViewById(R.id.resumeButton).setOnClickListener(go);
    }
}
