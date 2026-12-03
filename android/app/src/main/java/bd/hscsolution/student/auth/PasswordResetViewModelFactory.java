package bd.hscsolution.student.auth;

import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

public final class PasswordResetViewModelFactory implements ViewModelProvider.Factory {
    private final AuthRepository repository;
    public PasswordResetViewModelFactory(AuthRepository repository) { this.repository = repository; }
    @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        if (modelClass.isAssignableFrom(PasswordResetViewModel.class)) return (T) new PasswordResetViewModel(repository);
        throw new IllegalArgumentException("Unknown ViewModel: " + modelClass);
    }
}
