package bd.hscsolution.student.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;
import bd.hscsolution.student.HscApplication;
import bd.hscsolution.student.R;
import bd.hscsolution.student.auth.AuthState;
import bd.hscsolution.student.auth.AuthViewModel;
import bd.hscsolution.student.auth.AuthViewModelFactory;
import bd.hscsolution.student.auth.GoogleSignInManager;

public final class LoginFragment extends Fragment {
    private AuthViewModel vm;
    private EditText email, password;
    private Button login;
    private View googleSignInButton;
    private ProgressBar progress;
    private TextView error;

    public LoginFragment() {
        super(R.layout.fragment_login);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        email = view.findViewById(R.id.emailInput);
        password = view.findViewById(R.id.passwordInput);
        login = view.findViewById(R.id.loginButton);
        googleSignInButton = view.findViewById(R.id.googleSignInButton);
        progress = view.findViewById(R.id.loginProgress);
        error = view.findViewById(R.id.errorText);

        vm = new ViewModelProvider(
                requireActivity(),
                new AuthViewModelFactory(((HscApplication) requireActivity().getApplication()).container().authRepository)
        ).get(AuthViewModel.class);

        view.findViewById(R.id.forgotPasswordButton).setOnClickListener(v -> {
            error.setText("");
            Navigation.findNavController(v).navigate(R.id.action_login_to_forgot_password);
        });

        view.findViewById(R.id.createAccountButton).setOnClickListener(v -> {
            error.setText("");
            Navigation.findNavController(v).navigate(R.id.action_login_to_register);
        });

        googleSignInButton.setOnClickListener(v -> {
            error.setText("");
            setLoading(true);
            String clientId = getString(R.string.google_web_client_id);

            new GoogleSignInManager(requireContext(), clientId).signIn(
                    requireActivity(),
                    new GoogleSignInManager.Callback() {
                        @Override
                        public void success(String idToken) {
                            if (!isAdded()) return;
                            requireActivity().runOnUiThread(() -> {
                                if (!isAdded()) return;
                                vm.googleLogin(idToken);
                            });
                        }

                        @Override
                        public void error(String message) {
                            if (!isAdded()) return;
                            requireActivity().runOnUiThread(() -> {
                                if (!isAdded()) return;
                                setLoading(false);
                                error.setText(message);
                                ErrorDialog.show(LoginFragment.this, message);
                            });
                        }
                    }
            );
        });

        login.setOnClickListener(v -> {
            error.setText("");
            String emailText = email.getText().toString().trim();
            String passwordText = password.getText().toString();
            if (emailText.isEmpty() || passwordText.isEmpty()) {
                error.setText("Email and password are required.");
                ErrorDialog.show(this, "Enter both your email address and password.");
                return;
            }
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(emailText).matches()) {
                error.setText("Enter a valid email address.");
                ErrorDialog.show(this, "Enter a valid email address.");
                return;
            }
            vm.login(emailText, passwordText);
        });

        vm.state().observe(getViewLifecycleOwner(), s -> {
            if (s instanceof AuthState.Loading) {
                setLoading(true);
            } else if (s instanceof AuthState.SignedIn) {
                setLoading(false);
                error.setText("");
            } else if (s instanceof AuthState.Error e) {
                setLoading(false);
                error.setText(e.message());
                ErrorDialog.show(this, e.message());
            } else {
                setLoading(false);
            }
        });
    }

    private void setLoading(boolean isLoading) {
        progress.setVisibility(isLoading ? View.VISIBLE : View.GONE);
        login.setEnabled(!isLoading);
        googleSignInButton.setEnabled(!isLoading);
    }
}