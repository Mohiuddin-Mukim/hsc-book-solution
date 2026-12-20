package bd.hscsolution.student;

import android.os.Build;
import android.os.Bundle;
import android.view.View;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;
import bd.hscsolution.student.auth.AuthState;
import bd.hscsolution.student.auth.AuthViewModel;
import bd.hscsolution.student.auth.AuthViewModelFactory;
import bd.hscsolution.student.auth.SessionEvents;
import bd.hscsolution.student.offline.WorkScheduler;
import bd.hscsolution.student.theme.ThemeManager;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public final class MainActivity extends AppCompatActivity {
    private AuthViewModel authViewModel;
    private NavController nav;
    private MaterialToolbar toolbar;
    private View bottomBar, appRoot;
    private BottomNavigationView bottomNav;

    private int selectedTab = R.id.homeFragment;
    private boolean wantBottomBar, imeVisible;
    private Insets sysInsets = Insets.NONE, imeInsets = Insets.NONE;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        ThemeManager.apply(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_main);

        appRoot = findViewById(R.id.appRoot);
        toolbar = findViewById(R.id.topAppBar);
        bottomBar = findViewById(R.id.bottomBar);
        bottomNav = findViewById(R.id.bottomNav);
        setupSystemBars();

        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host);
        if (navHostFragment != null) {
            nav = navHostFragment.getNavController();
        } else {
            throw new IllegalStateException("NavHostFragment not found for R.id.nav_host");
        }
        setupNavigationChrome();

        authViewModel = new ViewModelProvider(this,
                new AuthViewModelFactory(((HscApplication) getApplication()).container().authRepository))
                .get(AuthViewModel.class);

        authViewModel.state().observe(this, s -> {
            NavDestination cur = nav.getCurrentDestination();
            if (cur == null) return;
            int id = cur.getId();
            if (s instanceof AuthState.SignedIn) {
                if (id == R.id.loginFragment) nav.navigate(R.id.action_login_to_home);
            } else if (s instanceof AuthState.SignedOut || s instanceof AuthState.Error) {
                if (id == R.id.homeFragment) {
                    nav.navigate(R.id.action_home_to_login);
                } else if (s instanceof AuthState.SignedOut && !isAuthDestination(id)) {
                    // Logout from Profile (or any deeper screen): clear the whole back stack.
                    nav.navigate(R.id.loginFragment, null,
                            new NavOptions.Builder().setPopUpTo(R.id.main_nav, true).build());
                }
            }
        });

        SessionEvents.expired().observe(this, expired -> {
            if (Boolean.TRUE.equals(expired)) {
                SessionEvents.clear();
                authViewModel.sessionExpired();
            }
        });

        if (state == null) authViewModel.restore();
        WorkScheduler.scheduleBaselineSync(this);
    }

    // ---------------------------------------------------------------- chrome

    private static boolean isTab(int id) {
        return id == R.id.homeFragment || id == R.id.searchFragment
                || id == R.id.offlineDownloadsFragment || id == R.id.profileFragment;
    }

    private static boolean isAuthDestination(int id) {
        return id == R.id.loginFragment || id == R.id.registerFragment || id == R.id.forgotPasswordFragment;
    }

    private void setupNavigationChrome() {
        toolbar.setNavigationOnClickListener(v -> {
            getOnBackPressedDispatcher().onBackPressed();
        });

        bottomNav.setOnItemSelectedListener(item -> {
            int target = item.getItemId();
            NavDestination cur = nav.getCurrentDestination();
            if (cur != null && cur.getId() == target) return true;
            NavOptions opts = new NavOptions.Builder()
                    .setLaunchSingleTop(true)
                    .setRestoreState(true)
                    .setPopUpTo(R.id.homeFragment, false, true)
                    .build();
            try {
                nav.navigate(target, null, opts);
                selectedTab = target;
                return true;
            } catch (IllegalArgumentException e) {
                return false;
            }
        });
        // Re-tapping a tab returns to that tab's root.
        bottomNav.setOnItemReselectedListener(item -> nav.popBackStack(item.getItemId(), false));

        nav.addOnDestinationChangedListener((controller, d, args) -> {
            int id = d.getId();
            boolean auth = isAuthDestination(id);
            boolean tab = isTab(id);
            boolean reader = id == R.id.questionDetailFragment;

            if (tab) selectedTab = id; // deep screens keep the tab they were opened from
            if (bottomNav.getMenu().findItem(selectedTab) != null)
                bottomNav.getMenu().findItem(selectedTab).setChecked(true);

            wantBottomBar = !auth && !reader;
            boolean showToolbar = !auth && !tab && !reader;
            toolbar.setVisibility(showToolbar ? View.VISIBLE : View.GONE);
            if (showToolbar) toolbar.setTitle(d.getLabel());
            applyInsets();
        });
    }

    private void setupSystemBars() {
        boolean night = ThemeManager.isNight(this);
        WindowInsetsControllerCompat c = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        c.setAppearanceLightStatusBars(!night);
        c.setAppearanceLightNavigationBars(!night);
        if (Build.VERSION.SDK_INT >= 29) getWindow().setNavigationBarContrastEnforced(false);

        ViewCompat.setOnApplyWindowInsetsListener(appRoot, (v, insets) -> {
            sysInsets = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            imeInsets = insets.getInsets(WindowInsetsCompat.Type.ime());
            imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime());
            applyInsets();
            return WindowInsetsCompat.CONSUMED;
        });
    }

    /** Status-bar inset on top; nav-bar/keyboard inset at the bottom (bottom bar is hidden while typing). */
    private void applyInsets() {
        boolean barVisible = wantBottomBar && !imeVisible;
        bottomBar.setVisibility(barVisible ? View.VISIBLE : View.GONE);
        bottomBar.setPadding(0, 0, 0, barVisible ? sysInsets.bottom : 0);
        int bottom = imeVisible ? imeInsets.bottom : (barVisible ? 0 : sysInsets.bottom);
        appRoot.setPadding(sysInsets.left, sysInsets.top, sysInsets.right, bottom);
    }

    @Override
    protected void onResume() {
        super.onResume();
        try {
            if (((HscApplication) getApplication()).container().authManager.accessTokenExpired())
                authViewModel.restore();
        } catch (Exception ignored) {}
    }
    @Override protected void onStart() {
        super.onStart();
        if (((HscApplication) getApplication()).container().authManager.currentUserId() != null) {
            bd.hscsolution.student.analytics.AnalyticsTracker.get(this).track(
                    "APP_STATE", java.util.Map.of("featureKey", "APP_LIFECYCLE",
                            "screenName", "APP", "state", "FOREGROUND"));
        }
    }

    @Override protected void onStop() {
        if (((HscApplication) getApplication()).container().authManager.currentUserId() != null) {
            bd.hscsolution.student.analytics.AnalyticsTracker.get(this).track(
                    "APP_STATE", java.util.Map.of("featureKey", "APP_LIFECYCLE",
                            "screenName", "APP", "state", "BACKGROUND"));
        }
        super.onStop();
    }

}
