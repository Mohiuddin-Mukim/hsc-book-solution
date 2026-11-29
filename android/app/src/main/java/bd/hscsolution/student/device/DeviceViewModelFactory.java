package bd.hscsolution.student.device;
import androidx.annotation.NonNull;
import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;

public final class DeviceViewModelFactory implements ViewModelProvider.Factory {
    private final DeviceRepository repo;
    public DeviceViewModelFactory(DeviceRepository repo) { this.repo = repo; }
    @NonNull @Override public <T extends ViewModel> T create(@NonNull Class<T> modelClass) {
        if (modelClass.isAssignableFrom(DeviceViewModel.class)) return (T) new DeviceViewModel(repo);
        throw new IllegalArgumentException("Unknown ViewModel: " + modelClass);
    }
}
